package edu.icesi.smartgrid.ami.simulador.execution;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.RunOptions;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile;
import edu.icesi.smartgrid.ami.simulador.transport.TransportResult;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;

/** External, immutable configuration for one local replay, burst, or explicitly faulted run. */
public record SimulationRunConfiguration(
        String runId,
        Profile profile,
        long seed,
        Instant simulatedStart,
        ZoneId zoneId,
        Duration cadence,
        String cadenceDeviationReason,
        int sampleCount,
        ConsumerProfile consumerProfile,
        DeviceCounts deviceCounts,
        RunOptions executionOptions,
        String transportAdapterId,
        int attemptBufferCapacity,
        String scenarioId,
        Map<FailureSelector, TransportResult.Outcome> injectedFailures) {

    public SimulationRunConfiguration {
        runId = requireText(runId, "runId");
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(simulatedStart, "simulatedStart");
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(cadence, "cadence");
        cadenceDeviationReason = Objects.requireNonNull(cadenceDeviationReason, "cadenceDeviationReason").trim();
        Objects.requireNonNull(consumerProfile, "consumerProfile");
        Objects.requireNonNull(deviceCounts, "deviceCounts");
        Objects.requireNonNull(executionOptions, "executionOptions");
        transportAdapterId = requireText(transportAdapterId, "transportAdapterId");
        scenarioId = requireText(scenarioId, "scenarioId");
        Objects.requireNonNull(injectedFailures, "injectedFailures");
        if (simulatedStart.getNano() != 0) {
            throw new IllegalArgumentException("simulatedStart must align to whole seconds");
        }
        if (cadence.isZero() || cadence.isNegative() || cadence.getNano() != 0) {
            throw new IllegalArgumentException("cadence must be a positive whole-second duration");
        }
        if (cadence.getSeconds() != 30 && cadence.getSeconds() != 60 && cadenceDeviationReason.isBlank()) {
            throw new IllegalArgumentException("non-source cadence must declare cadence.deviation_reason");
        }
        if (sampleCount < 0) {
            throw new IllegalArgumentException("sampleCount must not be negative");
        }
        if (attemptBufferCapacity < 1) {
            throw new IllegalArgumentException("attemptBufferCapacity must be positive");
        }
        Map<FailureSelector, TransportResult.Outcome> orderedFailures = new LinkedHashMap<>();
        injectedFailures.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator
                        .comparing((FailureSelector key) -> key.sourceKind().ordinal())
                        .thenComparing(key -> key.deviceId().value())
                        .thenComparingLong(FailureSelector::sequenceNumber)))
                .forEach(entry -> orderedFailures.put(entry.getKey(), entry.getValue()));
        injectedFailures = Collections.unmodifiableMap(orderedFailures);
        if (profile == Profile.BURST && !executionOptions.minimumWallInterval().isZero()) {
            throw new IllegalArgumentException("BURST profile requires zero wall pacing");
        }
        if (profile == Profile.FAILURE_INJECTION && injectedFailures.isEmpty()) {
            throw new IllegalArgumentException("FAILURE_INJECTION requires at least one explicit message outcome");
        }
        if (profile != Profile.FAILURE_INJECTION && !injectedFailures.isEmpty()) {
            throw new IllegalArgumentException("injected failures are only allowed for FAILURE_INJECTION profile");
        }
        for (Map.Entry<FailureSelector, TransportResult.Outcome> entry : injectedFailures.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "failure selector");
            Objects.requireNonNull(entry.getValue(), "failure outcome");
            if (entry.getValue() == TransportResult.Outcome.ACKNOWLEDGED) {
                throw new IllegalArgumentException("failure profile cannot synthesize ACK");
            }
        }
        try {
            simulatedStart.plus(cadence.multipliedBy(Math.max(0, sampleCount - 1L)));
        } catch (ArithmeticException | java.time.DateTimeException overflow) {
            throw new IllegalArgumentException("configured simulated interval is outside the supported time range", overflow);
        }
        edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.validateTemporalProjection(
                simulatedStart, zoneId, cadence, sampleCount);
    }

    /** Makes a fresh run identity; seed and all other configuration remain caller-controlled. */
    public static String newRunId() {
        return UUID.randomUUID().toString();
    }

    /** Duration between first and last simulated sample; it is independent of wall-clock pacing. */
    public Duration simulatedDuration() {
        return cadence.multipliedBy(Math.max(0, sampleCount - 1L));
    }

    public long expectedDeviceStreams() {
        return deviceCounts.total();
    }

    /** Strict properties binding; the caller owns reading the external file or environment. */
    public static SimulationRunConfiguration fromProperties(Properties properties) {
        Objects.requireNonNull(properties, "properties");
        Profile profile = Profile.valueOf(required(properties, "profile"));
        int failureCount = integer(properties, "failure.count", 0);
        if (failureCount < 0) {
            throw new IllegalArgumentException("failure.count must not be negative");
        }
        Map<FailureSelector, TransportResult.Outcome> failures = new HashMap<>();
        for (int index = 0; index < failureCount; index++) {
            String prefix = "failure." + index + ".";
            FailureSelector selector = new FailureSelector(
                    SourceKind.valueOf(required(properties, prefix + "source_kind")),
                    new EntityId(required(properties, prefix + "device_id")),
                    longValue(properties, prefix + "sequence"));
            TransportResult.Outcome outcome = TransportResult.Outcome.valueOf(
                    required(properties, prefix + "outcome"));
            if (failures.putIfAbsent(selector, outcome) != null) {
                throw new IllegalArgumentException("duplicate failure selector: " + selector);
            }
        }
        rejectUnknownProperties(properties, failureCount);
        long cadenceSeconds = longValue(properties, "cadence.seconds");
        long wallIntervalMillis = longValue(properties, "execution.minimum_wall_interval_ms");
        long terminationMillis = longValue(properties, "execution.termination_timeout_ms");
        return new SimulationRunConfiguration(
                required(properties, "run.id"),
                profile,
                longValue(properties, "seed"),
                Instant.parse(required(properties, "simulated.start")),
                ZoneId.of(required(properties, "zone")),
                Duration.ofSeconds(cadenceSeconds),
                properties.getProperty("cadence.deviation_reason", ""),
                integer(properties, "sample.count", -1),
                ConsumerProfile.valueOf(required(properties, "consumer.profile")),
                new DeviceCounts(
                        integer(properties, "devices.smart_meters", -1),
                        integer(properties, "devices.macro_meters", -1),
                        integer(properties, "devices.field_terminals", -1)),
                new RunOptions(
                        integer(properties, "execution.max_concurrent", -1),
                        integer(properties, "execution.max_pending", -1),
                        Duration.ofMillis(wallIntervalMillis),
                        Duration.ofMillis(terminationMillis)),
                required(properties, "transport.adapter_id"),
                integer(properties, "attempt.buffer_capacity", -1),
                required(properties, "scenario.id"),
                failures);
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("missing required run property: " + key);
        }
        return value.trim();
    }

    private static int integer(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) {
            if (defaultValue != -1) {
                return defaultValue;
            }
            throw new IllegalArgumentException("missing required run property: " + key);
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("invalid integer run property: " + key, invalid);
        }
    }

    private static long longValue(Properties properties, String key) {
        String value = required(properties, key);
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("invalid long run property: " + key, invalid);
        }
    }

    private static void rejectUnknownProperties(Properties properties, int failureCount) {
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("failure.")) {
                String[] parts = key.split("\\.");
                if (parts.length == 3 && parts[1].matches("\\d+")) {
                    int index = Integer.parseInt(parts[1]);
                    if (index >= 0 && index < failureCount
                            && (parts[2].equals("source_kind") || parts[2].equals("device_id")
                                    || parts[2].equals("sequence") || parts[2].equals("outcome"))) {
                        continue;
                    }
                }
                if (key.equals("failure.count")) {
                    continue;
                }
                throw new IllegalArgumentException("unknown or out-of-range failure property: " + key);
            }
            if (!ALLOWED_PROPERTIES.contains(key)) {
                throw new IllegalArgumentException("unknown run property: " + key);
            }
        }
    }

    private static final java.util.Set<String> ALLOWED_PROPERTIES = java.util.Set.of(
            "run.id", "profile", "seed", "simulated.start", "zone", "cadence.seconds",
            "cadence.deviation_reason", "sample.count",
            "consumer.profile", "devices.smart_meters", "devices.macro_meters", "devices.field_terminals",
            "execution.max_concurrent", "execution.max_pending", "execution.minimum_wall_interval_ms",
            "execution.termination_timeout_ms", "transport.adapter_id", "attempt.buffer_capacity", "scenario.id");

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(name + " must be non-blank and contain no control characters");
        }
        return value;
    }

    public enum Profile {
        REPLAY,
        BURST,
        FAILURE_INJECTION
    }

    public record DeviceCounts(int smartMeters, int macroMeters, int fieldTerminals) {
        public DeviceCounts {
            if (smartMeters < 0 || macroMeters < 0 || fieldTerminals < 0) {
                throw new IllegalArgumentException("device counts must not be negative");
            }
            Math.addExact(Math.addExact(smartMeters, macroMeters), fieldTerminals);
        }

        public long total() {
            return (long) smartMeters + macroMeters + fieldTerminals;
        }
    }

    /** A synthetic result is applied to this stable per-device sequence, regardless of thread interleaving. */
    public record FailureSelector(SourceKind sourceKind, EntityId deviceId, long sequenceNumber) {
        public FailureSelector {
            Objects.requireNonNull(sourceKind, "sourceKind");
            Objects.requireNonNull(deviceId, "deviceId");
            if (sequenceNumber < 1) {
                throw new IllegalArgumentException("failure sequenceNumber must be positive");
            }
        }
    }
}
