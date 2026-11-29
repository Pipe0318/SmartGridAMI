package edu.icesi.smartgrid.ami.distributed.r7;

import com.fasterxml.jackson.databind.JsonNode;
import edu.icesi.smartgrid.ami.analitica.r7.*;
import edu.icesi.smartgrid.ami.distributed.*;
import java.time.YearMonth;
import java.util.*;

/** One circuit-year per durable job; months remain ordered for consecutive-month classification. */
public final class SharedR7Engine implements AnnualEngine {
    private final HistoricalSource source;
    private final String librarySha256;
    public SharedR7Engine() throws ReflectiveOperationException {
        String name = Config.env("AMI_HISTORICAL_SOURCE", "");
        if (name.isBlank()) throw new IllegalArgumentException("Falta proveedor historico real AMI_HISTORICAL_SOURCE");
        source = (HistoricalSource) Class.forName(name).getConstructor().newInstance();
        librarySha256 = artifactHash();
    }
    @Override public List<String> circuits(String request) throws Exception {
        var parsed = Json.read(request);
        require(librarySha256.equals(Json.text(parsed, "analyticsJarSha256")), "El JAR R7 no coincide con la solicitud");
        return source.circuits(parsed);
    }
    @Override public String calculate(String requestJson, String circuit) throws Exception {
        JsonNode request = Json.read(requestJson);
        require(librarySha256.equals(Json.text(request, "analyticsJarSha256")), "El worker tiene otro JAR R7");
        int year = request.path("year").asInt();
        R7ProcessingContext context = source.context(request, circuit);
        require(context.firstMonth().equals(YearMonth.of(year, 1)) && context.lastMonth().equals(YearMonth.of(year, 12)), "Rango anual distinto");
        require(context.dataVersion().value().equals(Json.text(request, "dataVersion")), "Version de datos distinta");
        require(context.topologyVersion().value().equals(Json.text(request, "topologyVersion")), "Version de topologia distinta");
        require(context.policy().policyVersion().value().equals(Json.text(request, "policyVersion")), "Politica distinta");
        require(context.normalizationPolicyVersion().value().equals(Json.text(request, "normalizationVersion")), "Normalizacion distinta");
        require(context.reportingZone().getId().equals(Json.text(request, "reportingZone")), "Zona de reporte distinta");
        require(context.topology().circuits().size() == 1 && context.topology().circuits().getFirst().id().value().equals(circuit), "Particion de circuito invalida");
        var classifier = new R7StreamingClassifier();
        var circuitId = new CircuitId(circuit);
        R7ClassificationCursor circuitCursor = classifier.startCircuit(context, circuitId);
        var transformerCursors = new HashMap<TransformerId, R7ClassificationCursor>();
        for (Transformer transformer : context.topologyIndex().transformersOrdered())
            transformerCursors.put(transformer.id(), classifier.startTransformer(context, transformer.id()));
        var monthlyOutputs = new ArrayList<Object>();
        for (int m = 1; m <= 12; m++) {
            YearMonth month = YearMonth.of(year, m);
            // Does not retain a year's normalized readings. P2 validates provenance and duplicates.
            Collection<NormalizationResult> normalized = source.month(context, month);
            var transformers = new ArrayList<TransformerMonthlyBalance>();
            for (TransformerBalancePartition partition : context.balanceTransformers(month, normalized)) {
                var classified = classifier.classify(partition, transformerCursors.get(partition.balance().transformerId()));
                transformerCursors.put(partition.balance().transformerId(), classified.nextCursor());
                transformers.add(classified.balance());
            }
            var classifiedCircuit = classifier.classify(context.balanceCircuit(circuitId, month, normalized), circuitCursor);
            circuitCursor = classifiedCircuit.nextCursor();
            monthlyOutputs.add(Map.of("month", month.toString(), "transformers", transformers, "circuit", classifiedCircuit.balance()));
        }
        require(circuitCursor.isComplete() && transformerCursors.values().stream().allMatch(R7ClassificationCursor::isComplete), "Faltan meses");
        return Json.write(Map.of("request", request, "circuitId", circuit, "reportingZone", context.reportingZone().getId(), "analyticsJarSha256", librarySha256, "months", monthlyOutputs));
    }
    private static String artifactHash() {
        try {
            var path = java.nio.file.Path.of(R7ProcessingContext.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!java.nio.file.Files.isRegularFile(path)) throw new IllegalStateException("R7 debe cargarse desde el JAR empaquetado para verificar su huella");
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            try (var input = new java.security.DigestInputStream(java.nio.file.Files.newInputStream(path), digest)) {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.io.IOException | java.net.URISyntaxException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("No se pudo verificar el JAR R7 cargado", e);
        }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalArgumentException(message); }
}
