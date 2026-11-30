package edu.icesi.smartgrid.ami.distributed.r7;

import com.fasterxml.jackson.databind.JsonNode;
import edu.icesi.smartgrid.ami.analitica.dataset.*;
import edu.icesi.smartgrid.ami.analitica.r7.*;
import edu.icesi.smartgrid.ami.distributed.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;

/** Reads the explicit P4 monthly exchange format, not the professor's raw cumulative CSV. */
public final class MonthlyCsvHistoricalSource implements HistoricalSource {
    private final Path root;
    private final JsonNode manifest;
    private final String manifestHash;
    private final TopologySnapshot topology;
    private final TopologyIndex fullIndex;
    private final R7Policy policy;
    private final int year;
    private static final Set<String> COLUMNS = Set.of("meter_id", "meter_kind", "energy_kwh", "complete", "source_record_id");

    public MonthlyCsvHistoricalSource() throws IOException {
        this(Path.of(requiredRoot()));
    }
    private static String requiredRoot() {
        String value = Config.env("AMI_HISTORICAL_ROOT", "");
        if (value.isBlank()) throw new IllegalArgumentException("Falta AMI_HISTORICAL_ROOT");
        return value;
    }
    public MonthlyCsvHistoricalSource(Path root) throws IOException {
        this.root = root.toRealPath();
        Path file = safe("manifest.json");
        byte[] bytes;
        try (var input = Files.newInputStream(file)) { bytes = input.readNBytes(16 * 1024 * 1024 + 1); }
        require(bytes.length <= 16 * 1024 * 1024, "Manifiesto supera limite de 16 MiB");
        manifestHash = digest(bytes);
        manifest = Json.MAPPER.readTree(bytes);
        require(Json.text(manifest, "format").equals("p4-monthly-v1"), "Formato historico no soportado");
        require(Json.text(manifest, "charset").equals("UTF-8") && Json.text(manifest, "delimiter").equals(","), "Encoding/separador del intercambio distintos");
        require(Json.text(manifest, "strategy").equals("MONTHLY_AGGREGATE") && Json.text(manifest, "unit").equals("KILOWATT_HOUR"), "Este proveedor solo acepta agregados mensuales preparados en kWh");
        year = manifest.path("year").asInt();
        require(manifest.path("year").isIntegralNumber() && year >= 1900 && year <= 9998, "Ano invalido");
        topology = Json.MAPPER.treeToValue(manifest.get("topology"), TopologySnapshot.class);
        fullIndex = TopologyIndex.forSnapshot(topology);
        policy = Json.MAPPER.treeToValue(manifest.get("policy"), R7Policy.class);
        require(topology.topologyVersion().value().equals(Json.text(manifest, "topologyVersion")), "Version topologica inconsistente");
        require(policy.policyVersion().value().equals(Json.text(manifest, "policyVersion")), "Version de politica inconsistente");
        ZoneId.of(Json.text(manifest, "reportingZone"));
        Json.text(manifest, "dataVersion"); Json.text(manifest, "normalizationVersion");
        Set<String> circuits = new HashSet<>();
        topology.circuits().forEach(c -> circuits.add(c.id().value()));
        Set<String> supplied = new HashSet<>(); manifest.path("partitions").fieldNames().forEachRemaining(supplied::add);
        require(!circuits.isEmpty() && circuits.equals(supplied), "El manifiesto debe incluir toda la poblacion de circuitos");
        for (String circuit : circuits) for (int m = 1; m <= 12; m++) {
            JsonNode descriptor = descriptor(circuit, YearMonth.of(year, m));
            require(descriptor.isObject(), "Falta descriptor de circuito/mes");
            if (descriptor.has("missing")) require(descriptor.get("missing").isBoolean(), "missing debe ser booleano explicito");
            if (!descriptor.path("missing").asBoolean(false)) {
                Json.text(descriptor, "file");
                require(Json.text(descriptor, "sha256").matches("[0-9a-f]{64}"), "Huella de particion invalida");
            }
        }
    }
    public String manifestSha256() { return manifestHash; }
    private JsonNode descriptor(String circuit, YearMonth month) { return manifest.path("partitions").path(circuit).path(month.toString()); }
    private void checkRequest(JsonNode request) {
        require(manifestHash.equals(Json.text(request, "historicalManifestSha256")), "Manifiesto historico distinto");
        require(request.path("year").asInt() == year, "Ano distinto");
        for (String key : List.of("dataVersion", "topologyVersion", "policyVersion", "normalizationVersion", "reportingZone"))
            require(Json.text(request, key).equals(Json.text(manifest, key)), "Metadatos historicos distintos: " + key);
    }
    @Override public List<String> circuits(JsonNode request) {
        checkRequest(request);
        return topology.circuits().stream().map(c -> c.id().value()).sorted().toList();
    }
    @Override public R7ProcessingContext context(JsonNode request, String circuit) {
        checkRequest(request);
        var circuits = topology.circuits().stream().filter(c -> c.id().value().equals(circuit)).toList();
        require(circuits.size() == 1, "Circuito fuera del inventario");
        var transformers = topology.transformers().stream().filter(t -> t.circuitId().value().equals(circuit)).toList();
        var transformerIds = new HashSet<TransformerId>(); transformers.forEach(t -> transformerIds.add(t.id()));
        var associations = topology.associations().stream().filter(a -> transformerIds.contains(a.transformerId())).toList();
        var meterIds = new HashSet<MeterId>(); associations.forEach(a -> meterIds.add(a.meterId()));
        var partition = new TopologySnapshot(topology.topologyVersion(), circuits, transformers,
                topology.macroMeters().stream().filter(m -> meterIds.contains(m.id())).toList(),
                topology.smartMeters().stream().filter(m -> meterIds.contains(m.id())).toList(), associations);
        return new R7ProcessingContext(new DataVersion(Json.text(manifest, "dataVersion")), topology.topologyVersion(),
                new NormalizationPolicyVersion(Json.text(manifest, "normalizationVersion")), YearMonth.of(year, 1), YearMonth.of(year, 12),
                ZoneId.of(Json.text(manifest, "reportingZone")), partition, policy);
    }
    @Override public Collection<NormalizationResult> month(R7ProcessingContext context, YearMonth month) throws IOException {
        String circuit = context.topology().circuits().getFirst().id().value();
        require(month.getYear() == year && context.dataVersion().value().equals(Json.text(manifest, "dataVersion")), "Particion fuera del contexto");
        JsonNode descriptor = descriptor(circuit, month);
        if (descriptor.path("missing").asBoolean(false)) return List.of();
        Path source = safe(Json.text(descriptor, "file"));
        var rows = new ArrayList<NormalizationResult>();
        var seen = new HashSet<MeterId>(); var sourceIds = new HashSet<String>();
        var mapping = new CsvColumnMapping(Map.of("meter_id", "meter_id", "meter_kind", "meter_kind", "energy_kwh", "energy_kwh", "complete", "complete", "source_record_id", "source_record_id"));
        var normalization = new EnergyNormalizationPolicy(context.normalizationPolicyVersion(), NormalizationStrategy.MONTHLY_AGGREGATE,
                EnergySourceUnit.KILOWATT_HOUR, Optional.empty(), Optional.empty());
        var summary = new DatasetCsvProcessor().process(source, StandardCharsets.UTF_8, ',', 256, mapping, COLUMNS,
                (row, ignored) -> {
                    try {
                        var id = new MeterId(row.required("meter_id"));
                        var kind = MeterKind.valueOf(row.required("meter_kind"));
                        boolean complete = switch (row.required("complete")) { case "true" -> true; case "false" -> false; default -> throw new IllegalArgumentException("complete debe ser booleano explicito"); };
                        var record = new MonthlyAggregate(id, month, new BigDecimal(row.required("energy_kwh")), EnergySourceUnit.KILOWATT_HOUR, row.required("source_record_id"), complete);
                        Instant start = month.atDay(1).atStartOfDay(context.reportingZone()).toInstant();
                        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(context.reportingZone()).toInstant();
                        // Monthly totals cannot be reassigned across partial-month/cross-circuit transfers.
                        var active = fullIndex.associationsForMeterDuring(id, start, end);
                        require(active.size() == 1 && active.getFirst().meterKind() == kind
                                && context.topologyIndex().transformer(active.getFirst().transformerId()).isPresent()
                                && !active.getFirst().effectiveFromInclusive().isAfter(start)
                                && (active.getFirst().effectiveToExclusive().isEmpty() || !active.getFirst().effectiveToExclusive().get().isBefore(end)),
                                "Agregado mensual ambiguo o dispositivo fuera de topologia");
                        require(seen.add(id) && sourceIds.add(record.sourceRecordId()), "Dispositivo/registro duplicado");
                        return context.normalize(id, kind, month, normalization, List.of(record));
                    } catch (IllegalArgumentException e) { throw new RecordMappingException("INVALID_MONTHLY_ROW", e.getMessage()); }
                }, rows::addAll, diagnostic -> { /* Summary preserves rejected count; never log row contents. */ });
        require(summary.rejectedRows() == 0, "El historico contiene filas rechazadas; no se publican subtotales silenciosos");
        require(summary.sourceSha256().equals(Json.text(descriptor, "sha256")), "Contenido historico modificado");
        return List.copyOf(rows);
    }
    private Path safe(String relative) throws IOException {
        require(!Path.of(relative).isAbsolute(), "La ruta historica debe ser relativa al manifiesto");
        Path candidate = root.resolve(relative).normalize().toRealPath();
        require(candidate.startsWith(root) && Files.isRegularFile(candidate), "Archivo fuera de la raiz historica");
        return candidate;
    }
    private static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static void require(boolean condition, String reason) { if (!condition) throw new IllegalArgumentException(reason); }
}
