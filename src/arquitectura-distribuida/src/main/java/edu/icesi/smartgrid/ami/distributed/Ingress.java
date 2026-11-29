package edu.icesi.smartgrid.ami.distributed;

import ami.p4v1.*;
import com.zeroc.Ice.Current;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;

public final class Ingress implements Ingestion {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
    private final Store store;
    private final AnnualEngine annual;
    public Ingress(Store store, AnnualEngine annual) { this.store = store; this.annual = annual; }

    private static void id(String value) {
        if (value == null || value.isBlank() || value.length() > 256 || value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Identificador invalido");
    }
    private static void time(String value) {
        if (value == null || value.length() != 19) throw new IllegalArgumentException("Fecha invalida");
        LocalDateTime.parse(value, TIME);
    }
    private static void metadata(Metadata m) {
        Objects.requireNonNull(m); id(m.messageId); id(m.runId); id(m.sourceKind);
        if (m.messageId.startsWith("annual:") || m.sequenceNumber < 0) throw new IllegalArgumentException("Metadatos invalidos");
    }
    private static Receipt receipt(String id, String status, String reason) {
        return new Receipt(id == null ? "" : id, status,
                status.equals("Accepted") || status.equals("Duplicate") ? "Persisted" : "None", reason);
    }
    @FunctionalInterface interface Receive { String run() throws Exception; }
    private Receipt receive(String id, Receive action) {
        try { return receipt(id, action.run(), ""); }
        catch (Store.QueueFull e) { return receipt(id, "RetryableFailure", "QUEUE_FULL"); }
        catch (IllegalArgumentException | NullPointerException | java.time.DateTimeException e) { return receipt(id, "Rejected", "INVALID_INPUT"); }
        catch (Exception e) { System.err.println("Ingesta: " + e.getClass().getSimpleName()); return receipt(id, "RetryableFailure", "DEPENDENCY_UNAVAILABLE"); }
    }
    private String enqueue(String kind, Object payload, Metadata metadata) throws Exception {
        String json = Json.write(Map.of("payload", payload, "metadata", metadata));
        return store.enqueue(metadata.messageId, metadata.runId, kind, json);
    }
    @Override public Receipt receiveTelemetry(Telemetry p, Metadata m, Current current) {
        return receive(m == null ? "" : m.messageId, () -> {
            metadata(m); Objects.requireNonNull(p); id(p.meterId); id(p.transformerId); id(p.eventCode); time(p.timestamp);
            if (!Set.of("SMART_METER", "MACRO_METER").contains(m.sourceKind)
                    || !Double.isFinite(p.voltageRms) || p.voltageRms < 0 || !Double.isFinite(p.activePower)
                    || !Double.isFinite(p.cumulativeKwh) || p.cumulativeKwh < 0) throw new IllegalArgumentException("R12 invalido");
            if (!store.knownDevice(p.meterId, p.transformerId, m.sourceKind)) return "Rejected";
            return enqueue("TELEMETRY", p, m);
        });
    }
    @Override public Receipt receiveFieldReport(FieldReport p, Metadata m, Current current) {
        return receive(m == null ? "" : m.messageId, () -> {
            metadata(m); Objects.requireNonNull(p); id(p.terminalId); id(p.affectedAssetId); id(p.reportKind); time(p.reportedAt);
            if (!m.sourceKind.equals("FIELD_TERMINAL") || !Set.of("PRIMARY_FUSE", "TRANSFORMER", "SERVICE_CONNECTION", "CIRCUIT_ELEMENT").contains(p.affectedAssetKind))
                throw new IllegalArgumentException("Reporte invalido");
            if (!store.knownDevice(p.terminalId, null, m.sourceKind)) return "Rejected";
            return enqueue("FIELD", p, m);
        });
    }
    @Override public Receipt scheduleAnnual(String requestJson, Current current) {
        String[] runId = {""};
        Receipt result = receive("", () -> {
            if (annual == null) return "Unavailable";
            if (requestJson == null || requestJson.length() > 65536) throw new IllegalArgumentException("Solicitud demasiado grande");
            var request = Json.read(requestJson);
            for (String key : List.of("runId", "dataVersion", "topologyVersion", "policyVersion", "normalizationVersion", "reportingZone", "analyticsJarSha256")) id(Json.text(request, key));
            java.time.ZoneId.of(Json.text(request, "reportingZone"));
            if (!Json.text(request, "analyticsJarSha256").matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Huella R7 invalida");
            if (!request.path("year").isIntegralNumber() || request.get("year").asInt() < 1900 || request.get("year").asInt() > 9998)
                throw new IllegalArgumentException("Ano invalido");
            String canonical = Json.write(Json.MAPPER.convertValue(request, TreeMap.class));
            runId[0] = Json.text(request, "runId");
            List<String> circuits = annual.circuits(canonical);
            circuits.forEach(Ingress::id);
            return store.enqueueAnnual(Json.text(request, "runId"), canonical, circuits);
        });
        result.messageId = runId[0];
        return result;
    }
}
