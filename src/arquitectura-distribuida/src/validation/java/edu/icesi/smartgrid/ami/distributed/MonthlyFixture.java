package edu.icesi.smartgrid.ami.distributed;

import edu.icesi.smartgrid.ami.analitica.r7.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;

/** Tiny, explicitly synthetic exchange dataset. Never represents the professor's annual CSV. */
final class MonthlyFixture {
    static String hash(Path file) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))); }
    static String libraryHash() throws Exception {
        return hash(Path.of(R7ProcessingContext.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
    }
    static String create(Path root) throws Exception {
        Files.createDirectories(root);
        var version = new TopologyVersion("fixture-topology-v1");
        var circuits = new ArrayList<Circuit>(); var transformers = new ArrayList<Transformer>();
        var macros = new ArrayList<MacroMeter>(); var smart = new ArrayList<SmartMeter>();
        var associations = new ArrayList<TopologyAssociation>();
        Map<String, Object> partitions = new TreeMap<>();
        for (int c = 1; c <= 2; c++) {
            var circuit = new CircuitId("C" + c); var transformer = new TransformerId("T" + c);
            var macro = new MeterId("M" + c); var meter = new MeterId("S" + c);
            circuits.add(new Circuit(circuit)); transformers.add(new Transformer(transformer, circuit));
            macros.add(new MacroMeter(macro)); smart.add(SmartMeter.withUnknownProfile(meter));
            for (var pair : List.of(Map.entry(macro, MeterKind.TRANSFORMER_MACRO_METER), Map.entry(meter, MeterKind.SMART_METER)))
                associations.add(new TopologyAssociation(new AssociationId("assoc-" + pair.getKey().value()), pair.getKey(), pair.getValue(), transformer, Instant.parse("2025-01-01T00:00:00Z"), Optional.empty()));
            Map<String, Object> months = new TreeMap<>();
            for (int m = 1; m <= 12; m++) {
                String month = YearMonth.of(2026, m).toString(), relative = "C" + c + "-" + month + ".csv";
                String csv = "meter_id,meter_kind,energy_kwh,complete,source_record_id\n"
                        + macro.value() + ",TRANSFORMER_MACRO_METER," + (c == 1 ? "1000" : "3000") + ",true," + macro.value() + ":" + month + "\n"
                        + meter.value() + ",SMART_METER," + (c == 1 ? "800" : "2850") + ",true," + meter.value() + ":" + month + "\n";
                Path file = root.resolve(relative); Files.writeString(file, csv, StandardCharsets.UTF_8);
                months.put(month, Map.of("file", relative, "sha256", hash(file)));
            }
            partitions.put(circuit.value(), months);
        }
        var topology = new TopologySnapshot(version, circuits, transformers, macros, smart, associations);
        var policy = new R7Policy(new R7PolicyVersion("fixture-policy-v1"), BigDecimal.ONE, new BigDecimal("15"), 3, 4, RoundingMode.HALF_UP);
        var manifest = new TreeMap<String, Object>();
        manifest.putAll(Map.of("format", "p4-monthly-v1", "charset", "UTF-8", "delimiter", ",", "strategy", "MONTHLY_AGGREGATE", "unit", "KILOWATT_HOUR", "year", 2026));
        manifest.putAll(Map.of("dataVersion", "fixture-data-v1", "topologyVersion", version.value(), "normalizationVersion", "fixture-monthly-v1", "policyVersion", policy.policyVersion().value(), "reportingZone", "America/Bogota"));
        manifest.put("topology", topology); manifest.put("policy", policy); manifest.put("partitions", partitions);
        Files.writeString(root.resolve("manifest.json"), Json.write(manifest));
        writeOracle(root.resolve("oracle.jsonl"));
        return Json.write(Map.of("runId", "fixture-annual", "year", 2026, "dataVersion", "fixture-data-v1", "topologyVersion", version.value(),
                "normalizationVersion", "fixture-monthly-v1", "policyVersion", policy.policyVersion().value(), "reportingZone", "America/Bogota",
                "historicalManifestSha256", hash(root.resolve("manifest.json")), "analyticsJarSha256", libraryHash()));
    }
    private static void writeOracle(Path target) throws Exception {
        StringBuilder lines = new StringBuilder();
        String jarHash = libraryHash();
        for (int c = 1; c <= 2; c++) for (int m = 1; m <= 12; m++) for (String kind : List.of("CIRCUIT", "TRANSFORMER")) {
            var row = new TreeMap<String, Object>();
            row.putAll(Map.of("entity_type", kind, "entity_id", (kind.equals("CIRCUIT") ? "C" : "T") + c, "month", YearMonth.of(2026, m).toString(),
                    "macro_kwh", c == 1 ? "1000" : "3000", "smart_kwh", c == 1 ? "800" : "2850", "loss_kwh", c == 1 ? "200" : "150", "loss_pct", c == 1 ? "20" : "5"));
            row.putAll(Map.of("coverage_fraction", "1", "expected_count", 1, "observed_count", 1, "quality_status", "VALID", "quality_flags", List.of(),
                    "classification", c == 2 ? "NORMAL" : m < 3 ? "WATCH" : "CRITICAL"));
            row.putAll(Map.of("data_version", "fixture-data-v1", "topology_version", "fixture-topology-v1", "normalization_version", "fixture-monthly-v1",
                    "policy_version", "fixture-policy-v1", "reporting_zone", "America/Bogota", "analytics_jar_sha256", jarHash));
            lines.append(Json.write(row)).append('\n');
        }
        Files.writeString(target, lines.toString());
    }
}
