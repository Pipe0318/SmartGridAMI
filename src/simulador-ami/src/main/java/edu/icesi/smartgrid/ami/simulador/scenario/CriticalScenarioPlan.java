package edu.icesi.smartgrid.ami.simulador.scenario;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Immutable, sample-count-bound scenario schedule. It has no clock, randomness, or execution side effects. */
public final class CriticalScenarioPlan {
    private final int sampleCount;
    private final List<CriticalTelemetryScenario> scenarios;
    private final Map<Integer, CriticalTelemetryScenario> bySample;
    private final Map<Integer, CriticalTelemetryScenario> recoveries;
    private final NavigableMap<Integer, CriticalTelemetryScenario> outages;

    public CriticalScenarioPlan(int sampleCount, List<CriticalTelemetryScenario> scenarios) {
        if (sampleCount < 0) {
            throw new IllegalArgumentException("sampleCount must not be negative");
        }
        Objects.requireNonNull(scenarios, "scenarios");
        this.sampleCount = sampleCount;

        List<CriticalTelemetryScenario> ordered = new ArrayList<>(scenarios);
        ordered.sort(Comparator.comparingInt(CriticalTelemetryScenario::sampleOrdinal));
        Map<Integer, CriticalTelemetryScenario> events = new HashMap<>();
        Map<Integer, CriticalTelemetryScenario> recoveryEvents = new HashMap<>();
        NavigableMap<Integer, CriticalTelemetryScenario> outageEvents = new TreeMap<>();
        for (CriticalTelemetryScenario scenario : ordered) {
            Objects.requireNonNull(scenario, "scenario");
            requireInRange(scenario.sampleOrdinal(), sampleCount, "event");
            if (events.putIfAbsent(scenario.sampleOrdinal(), scenario) != null) {
                throw new IllegalArgumentException("only one scenario may be scheduled per sample ordinal");
            }
            if (scenario.kind() == CriticalTelemetryScenario.Kind.LAST_GASP) {
                if (scenario.recoverySampleOrdinal() != null) {
                    requireInRange(scenario.recoverySampleOrdinal(), sampleCount, "recovery");
                    if (events.containsKey(scenario.recoverySampleOrdinal())
                            || recoveryEvents.putIfAbsent(scenario.recoverySampleOrdinal(), scenario) != null) {
                        throw new IllegalArgumentException("scenario and recovery positions must be unique");
                    }
                }
                outageEvents.put(scenario.sampleOrdinal(), scenario);
            }
        }
        Integer activeRecoveryOrdinal = null;
        for (CriticalTelemetryScenario scenario : ordered) {
            if (activeRecoveryOrdinal != null && scenario.sampleOrdinal() < activeRecoveryOrdinal) {
                throw new IllegalArgumentException("no other scenario may occur during a last-gasp outage");
            }
            if (recoveryEvents.containsKey(scenario.sampleOrdinal())) {
                throw new IllegalArgumentException("a recovery sample cannot also carry another scenario");
            }
            if (scenario.kind() == CriticalTelemetryScenario.Kind.LAST_GASP) {
                activeRecoveryOrdinal = scenario.recoverySampleOrdinal() == null
                        ? Integer.MAX_VALUE : scenario.recoverySampleOrdinal();
            } else if (activeRecoveryOrdinal != null && scenario.sampleOrdinal() >= activeRecoveryOrdinal) {
                activeRecoveryOrdinal = null;
            }
        }
        this.scenarios = List.copyOf(ordered);
        this.bySample = Map.copyOf(events);
        this.recoveries = Map.copyOf(recoveryEvents);
        this.outages = Collections.unmodifiableNavigableMap(outageEvents);
    }

    public static CriticalScenarioPlan empty(int sampleCount) {
        return new CriticalScenarioPlan(sampleCount, List.of());
    }

    public int sampleCount() {
        return sampleCount;
    }

    public List<CriticalTelemetryScenario> scenarios() {
        return scenarios;
    }

    Optional<CriticalTelemetryScenario> scenarioAt(int ordinal) {
        return Optional.ofNullable(bySample.get(ordinal));
    }

    Optional<CriticalTelemetryScenario> recoveryAt(int ordinal) {
        return Optional.ofNullable(recoveries.get(ordinal));
    }

    boolean suppresses(int ordinal) {
        CriticalTelemetryScenario outage = outageAt(ordinal);
        return outage != null && ordinal > outage.sampleOrdinal();
    }

    int intentionallySuppressedSampleCount() {
        int suppressed = 0;
        for (CriticalTelemetryScenario outage : outages.values()) {
            int endExclusive = outage.recoverySampleOrdinal() == null
                    ? sampleCount : outage.recoverySampleOrdinal();
            suppressed = Math.addExact(suppressed, Math.max(0, endExclusive - outage.sampleOrdinal() - 1));
        }
        return suppressed;
    }

    Optional<BigDecimal> outagePowerAt(int ordinal) {
        CriticalTelemetryScenario outage = outageAt(ordinal);
        return outage == null ? Optional.empty() : Optional.of(outage.outageActivePower());
    }

    Optional<BigDecimal> effectivePowerAt(int ordinal) {
        CriticalTelemetryScenario event = bySample.get(ordinal);
        if (event != null && event.kind() == CriticalTelemetryScenario.Kind.OVERLOAD) {
            return Optional.of(event.eventValue());
        }
        return outagePowerAt(ordinal);
    }

    private CriticalTelemetryScenario outageAt(int ordinal) {
        Map.Entry<Integer, CriticalTelemetryScenario> entry = outages.floorEntry(ordinal);
        if (entry == null || (entry.getValue().recoverySampleOrdinal() != null
                && ordinal >= entry.getValue().recoverySampleOrdinal())) {
            return null;
        }
        return entry.getValue();
    }

    private static void requireInRange(int ordinal, int count, String description) {
        if (ordinal < 0 || ordinal >= count) {
            throw new IllegalArgumentException(description + " sample ordinal must be within the generation request");
        }
    }
}
