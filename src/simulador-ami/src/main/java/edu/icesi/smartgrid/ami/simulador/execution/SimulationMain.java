package edu.icesi.smartgrid.ami.simulador.execution;

import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.DeviceStream;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.GenerationRequest;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.Measurements;
import edu.icesi.smartgrid.ami.simulador.scenario.CriticalScenarioPlan;
import edu.icesi.smartgrid.ami.simulador.scenario.CriticalTelemetryScenario;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReportGenerator;
import edu.icesi.smartgrid.ami.simulador.scenario.ScenarioTelemetryGenerator;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.transport.IceClientConfiguration;
import edu.icesi.smartgrid.ami.simulador.transport.LocalValidationTransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.ProvisionalIceTransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.TransportResult;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Executable entry point for a config-driven local or provisional Ice simulator run. */
public final class SimulationMain {
    private static final Set<String> RUN_KEYS = Set.of(
            "run.id", "profile", "seed", "simulated.start", "zone", "cadence.seconds",
            "cadence.deviation_reason", "sample.count", "consumer.profile", "devices.smart_meters",
            "devices.macro_meters", "devices.field_terminals", "execution.max_concurrent",
            "execution.max_pending", "execution.minimum_wall_interval_ms", "execution.termination_timeout_ms",
            "transport.adapter_id", "attempt.buffer_capacity", "scenario.id", "failure.count");
    private static final List<String> EVENT_FIELDS = List.of("source_kind", "device_id", "ordinal", "kind", "code",
            "threshold", "value", "recovery_ordinal", "recovery_code", "outage_active_power_kw");
    private static final List<String> REPORT_FIELDS = List.of("terminal_id", "report_kind", "affected_asset_id", "reported_at");

    private SimulationMain() { }

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length != 1) {
            throw new IllegalArgumentException("usage: SimulationMain <simulation.properties>");
        }
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(args[0]))) {
            properties.load(reader);
        }
        RunManifest manifest = execute(properties);
        System.out.printf("run=%s status=%s streams=%d generated=%d attempted=%d failed=%d wall_ms=%d%n",
                manifest.configuration().runId(), manifest.status(), manifest.execution().dispatchedDeviceStreams(),
                manifest.generatedMessages(), manifest.execution().attemptedEmissions(),
                manifest.execution().failedEmissions(), manifest.wallDuration().toMillis());
        System.out.printf("transport_outcomes={ack:%d,rejected:%d,unclassified:%d,timeout:%d,connection:%d,protocol:%d,send_failure:%d} retained=%d evicted=%d ack_percent=%s%n",
                manifest.transport().acknowledged(), manifest.transport().rejected(),
                manifest.transport().unclassifiedResponses(), manifest.transport().timedOut(),
                manifest.transport().connectionFailures(), manifest.transport().protocolErrors(),
                manifest.transport().sendFailures(), manifest.retainedAttemptRecords(), manifest.evictedAttemptRecords(),
                manifest.acknowledgementRatePercent().isPresent()
                        ? String.format(java.util.Locale.ROOT, "%.2f", manifest.acknowledgementRatePercent().getAsDouble())
                        : "n/a");
    }

    public static RunManifest execute(Properties properties) throws InterruptedException {
        validatePropertyNames(properties);
        Properties runProperties = new Properties();
        for (String key : RUN_KEYS) {
            String value = properties.getProperty(key);
            if (value != null) runProperties.setProperty(key, value);
        }
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("failure.")) runProperties.setProperty(key, properties.getProperty(key));
        }
        SimulationRunConfiguration configuration = SimulationRunConfiguration.fromProperties(runProperties);
        TopologySnapshot topology = topology(properties);
        GenerationRequest generation = new GenerationRequest(configuration.seed(), configuration.simulatedStart(),
                configuration.zoneId(), configuration.cadence(), configuration.sampleCount(), BigDecimal.ZERO, "Normal");
        BigDecimal voltage = decimal(properties, "measurement.voltage_rms");
        BigDecimal smartPower = decimal(properties, "measurement.smart_active_power_kw");
        BigDecimal macroPower = decimal(properties, "measurement.macro_active_power_kw");
        ConsumerProfile consumerProfile = configuration.consumerProfile();
        Map<DeviceKey, List<CriticalTelemetryScenario>> scenarios = scenarios(properties, topology);
        Map<EntityId, List<FieldReportGenerator.ScheduledReport>> reports = reports(properties, topology);

        return SimulationRunExecutor.run(configuration, topology, (runConfig, snapshot, reference) -> {
            if (reference.sourceKind() == SourceKind.SMART_METER) {
                CriticalScenarioPlan plan = new CriticalScenarioPlan(runConfig.sampleCount(),
                        scenarios.getOrDefault(new DeviceKey(reference.deviceId(), SourceKind.SMART_METER), List.of()));
                var readings = ScenarioTelemetryGenerator.generateSmartMeter(snapshot, reference.deviceId(),
                        consumerProfile, generation,
                        ignored -> new Measurements(voltage, smartPower), plan);
                return new DeviceStream(reference.deviceId(), SourceKind.SMART_METER, readings);
            }
            if (reference.sourceKind() == SourceKind.MACRO_METER) {
                CriticalScenarioPlan plan = new CriticalScenarioPlan(runConfig.sampleCount(),
                        scenarios.getOrDefault(new DeviceKey(reference.deviceId(), SourceKind.MACRO_METER), List.of()));
                var readings = ScenarioTelemetryGenerator.generateMacroMeter(snapshot, reference.deviceId(), generation,
                        ignored -> new Measurements(voltage, macroPower), plan);
                return new DeviceStream(reference.deviceId(), SourceKind.MACRO_METER, readings);
            }
            var fieldReports = FieldReportGenerator.generate(snapshot, reference.deviceId(),
                    reports.getOrDefault(reference.deviceId(), List.of()));
            return new DeviceStream(reference.deviceId(), SourceKind.FIELD_TERMINAL, fieldReports);
        }, adapterId -> createAdapter(adapterId, properties));
    }

    private static TransportAdapter createAdapter(String adapterId, Properties properties) {
        return switch (adapterId) {
            case "local" -> new LocalValidationTransportAdapter();
            case "ice" -> ProvisionalIceTransportAdapter.connect(new IceClientConfiguration(
                    required(properties, "ice.telemetry_proxy"), required(properties, "ice.field_report_proxy"),
                    Duration.ofMillis(longValue(properties, "ice.invocation_timeout_ms")),
                    ZoneId.of(required(properties, "ice.field_report_zone"))));
            default -> throw new IllegalArgumentException("transport.adapter_id must be local or ice");
        };
    }

    private static TopologySnapshot topology(Properties properties) {
        List<Circuit> circuits = new ArrayList<>();
        int circuitCount = count(properties, "topology.circuit.count");
        for (int index = 0; index < circuitCount; index++) {
            circuits.add(new Circuit(id(properties, indexed("topology.circuit", index, "id"))));
        }
        List<Transformer> transformers = new ArrayList<>();
        int transformerCount = count(properties, "topology.transformer.count");
        for (int index = 0; index < transformerCount; index++) {
            transformers.add(new Transformer(id(properties, indexed("topology.transformer", index, "id")),
                    id(properties, indexed("topology.transformer", index, "circuit_id"))));
        }
        List<SmartMeter> smartMeters = new ArrayList<>();
        int smartCount = count(properties, "topology.smart_meter.count");
        for (int index = 0; index < smartCount; index++) {
            smartMeters.add(new SmartMeter(id(properties, indexed("topology.smart_meter", index, "id")),
                    id(properties, indexed("topology.smart_meter", index, "transformer_id"))));
        }
        List<MacroMeter> macroMeters = new ArrayList<>();
        int macroCount = count(properties, "topology.macro_meter.count");
        for (int index = 0; index < macroCount; index++) {
            macroMeters.add(new MacroMeter(id(properties, indexed("topology.macro_meter", index, "id")),
                    id(properties, indexed("topology.macro_meter", index, "transformer_id"))));
        }
        List<FieldTerminal> terminals = new ArrayList<>();
        int terminalCount = count(properties, "topology.field_terminal.count");
        for (int index = 0; index < terminalCount; index++) {
            terminals.add(new FieldTerminal(id(properties, indexed("topology.field_terminal", index, "id"))));
        }
        return new TopologySnapshot(circuits, transformers, smartMeters, macroMeters, terminals);
    }

    private static Map<DeviceKey, List<CriticalTelemetryScenario>> scenarios(Properties properties,
                                                                               TopologySnapshot topology) {
        Map<DeviceKey, List<CriticalTelemetryScenario>> result = new HashMap<>();
        int count = count(properties, "scenario.event.count");
        for (int index = 0; index < count; index++) {
            String prefix = "scenario.event." + index + ".";
            SourceKind source = SourceKind.valueOf(required(properties, prefix + "source_kind"));
            if (source == SourceKind.FIELD_TERMINAL) {
                throw new IllegalArgumentException("critical telemetry scenarios require a smart or macro meter");
            }
            EntityId device = id(properties, prefix + "device_id");
            if (source == SourceKind.SMART_METER) topology.requireSmartMeter(device);
            else topology.requireMacroMeter(device);
            int ordinal = integer(properties, prefix + "ordinal");
            String code = required(properties, prefix + "code");
            CriticalTelemetryScenario.Kind kind = CriticalTelemetryScenario.Kind.valueOf(required(properties, prefix + "kind"));
            BigDecimal threshold = optionalDecimal(properties, prefix + "threshold");
            BigDecimal value = optionalDecimal(properties, prefix + "value");
            Integer recovery = optionalInteger(properties, prefix + "recovery_ordinal");
            String recoveryCode = optional(properties, prefix + "recovery_code");
            BigDecimal outagePower = optionalDecimal(properties, prefix + "outage_active_power_kw");
            CriticalTelemetryScenario scenario = switch (kind) {
                case VOLTAGE_DROP -> CriticalTelemetryScenario.voltageDrop(ordinal, code, required(threshold), required(value));
                case OVERVOLTAGE -> CriticalTelemetryScenario.overvoltage(ordinal, code, required(threshold), required(value));
                case OVERLOAD -> CriticalTelemetryScenario.overload(ordinal, code, required(threshold), required(value));
                case TAMPER -> CriticalTelemetryScenario.tamper(ordinal, code);
                case LAST_GASP -> recovery == null
                        ? CriticalTelemetryScenario.lastGasp(ordinal, code, required(outagePower))
                        : CriticalTelemetryScenario.lastGasp(ordinal, code, recovery, required(recoveryCode), required(outagePower));
            };
            result.computeIfAbsent(new DeviceKey(device, source), ignored -> new ArrayList<>()).add(scenario);
        }
        result.replaceAll((device, events) -> List.copyOf(events));
        return Map.copyOf(result);
    }

    private static Map<EntityId, List<FieldReportGenerator.ScheduledReport>> reports(Properties properties,
                                                                                         TopologySnapshot topology) {
        Map<EntityId, List<FieldReportGenerator.ScheduledReport>> result = new HashMap<>();
        int count = count(properties, "field_report.count");
        for (int index = 0; index < count; index++) {
            String prefix = "field_report." + index + ".";
            EntityId terminal = id(properties, prefix + "terminal_id");
            topology.requireFieldTerminal(terminal);
            FieldReport.ReportKind kind = FieldReport.ReportKind.valueOf(required(properties, prefix + "report_kind"));
            EntityId asset = id(properties, prefix + "affected_asset_id");
            Instant reportedAt = Instant.parse(required(properties, prefix + "reported_at"));
            result.computeIfAbsent(terminal, ignored -> new ArrayList<>())
                    .add(new FieldReportGenerator.ScheduledReport(kind, asset, reportedAt));
        }
        result.replaceAll((terminal, scheduled) -> List.copyOf(scheduled));
        return Map.copyOf(result);
    }

    private static void validatePropertyNames(Properties properties) {
        Set<String> allowed = new java.util.HashSet<>(RUN_KEYS);
        allowed.addAll(Set.of("measurement.voltage_rms", "measurement.smart_active_power_kw",
                "measurement.macro_active_power_kw", "ice.telemetry_proxy", "ice.field_report_proxy",
                "ice.invocation_timeout_ms", "ice.field_report_zone", "scenario.event.count", "field_report.count"));
        for (String kind : List.of("circuit", "transformer", "smart_meter", "macro_meter", "field_terminal")) {
            String base = "topology." + kind;
            allowed.add(base + ".count");
            int count = count(properties, base + ".count");
            List<String> fields = switch (kind) {
                case "circuit", "field_terminal" -> List.of("id");
                case "transformer" -> List.of("id", "circuit_id");
                default -> List.of("id", "transformer_id");
            };
            for (int i = 0; i < count; i++) for (String field : fields) allowed.add(indexed(base, i, field));
        }
        int eventCount = count(properties, "scenario.event.count");
        for (int i = 0; i < eventCount; i++) for (String field : EVENT_FIELDS) allowed.add("scenario.event." + i + "." + field);
        int reportCount = count(properties, "field_report.count");
        for (int i = 0; i < reportCount; i++) for (String field : REPORT_FIELDS) allowed.add("field_report." + i + "." + field);
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("failure.")) continue; // Strict index and field checks are performed by SimulationRunConfiguration.
            if (!allowed.contains(key)) throw new IllegalArgumentException("unknown simulation property: " + key);
        }
        if ("ice".equals(properties.getProperty("transport.adapter_id"))) {
            required(properties, "ice.telemetry_proxy");
            required(properties, "ice.field_report_proxy");
            required(properties, "ice.field_report_zone");
            longValue(properties, "ice.invocation_timeout_ms");
        }
    }

    private static String indexed(String prefix, int index, String field) { return prefix + "." + index + "." + field; }
    private static int count(Properties p, String key) { return integer(p, key, 0); }
    private static int integer(Properties p, String key) { return integer(p, key, -1); }
    private static int integer(Properties p, String key, int fallback) {
        String value = p.getProperty(key);
        if (value == null) {
            if (fallback >= 0) return fallback;
            throw new IllegalArgumentException("missing simulation property: " + key);
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed < 0) throw new NumberFormatException("negative count");
            return parsed;
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("invalid non-negative integer property: " + key, invalid);
        }
    }
    private static long longValue(Properties p, String key) {
        try { return Long.parseLong(required(p, key)); }
        catch (NumberFormatException invalid) { throw new IllegalArgumentException("invalid long property: " + key, invalid); }
    }
    private static BigDecimal decimal(Properties p, String key) { return new BigDecimal(required(p, key)); }
    private static BigDecimal optionalDecimal(Properties p, String key) {
        String value = optional(p, key);
        return value == null ? null : new BigDecimal(value);
    }
    private static Integer optionalInteger(Properties p, String key) {
        String value = optional(p, key);
        return value == null ? null : Integer.valueOf(value);
    }
    private static String optional(Properties p, String key) {
        String value = p.getProperty(key);
        return value == null || value.isBlank() ? null : value.trim();
    }
    private static String required(Properties p, String key) {
        String value = p.getProperty(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("missing simulation property: " + key);
        return value.trim();
    }
    private static EntityId id(Properties p, String key) { return new EntityId(required(p, key)); }
    private static <T> T required(T value) {
        if (value == null) throw new IllegalArgumentException("scenario configuration is missing a required value");
        return value;
    }
    private record DeviceKey(EntityId deviceId, SourceKind kind) { }
}
