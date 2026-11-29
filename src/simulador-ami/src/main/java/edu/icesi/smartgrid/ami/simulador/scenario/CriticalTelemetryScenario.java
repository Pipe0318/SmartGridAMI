package edu.icesi.smartgrid.ami.simulador.scenario;

import java.math.BigDecimal;
import java.util.Objects;

/** One caller-configured critical event at a deterministic sample ordinal. Codes are not standardized here. */
public record CriticalTelemetryScenario(
        int sampleOrdinal,
        Kind kind,
        String eventCode,
        BigDecimal threshold,
        BigDecimal eventValue,
        Integer recoverySampleOrdinal,
        String recoveryEventCode,
        BigDecimal outageActivePower) {

    public CriticalTelemetryScenario {
        if (sampleOrdinal < 0) {
            throw new IllegalArgumentException("sampleOrdinal must not be negative");
        }
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(eventCode, "eventCode");
        if (eventCode.isBlank()) {
            throw new IllegalArgumentException("eventCode must be caller-defined and non-blank");
        }

        switch (kind) {
            case VOLTAGE_DROP -> {
                requireThresholdPair(threshold, eventValue);
                if (eventValue.compareTo(threshold) >= 0) {
                    throw new IllegalArgumentException("voltage-drop value must be below its configured threshold");
                }
                requireNoRecovery();
            }
            case OVERVOLTAGE -> {
                requireThresholdPair(threshold, eventValue);
                if (eventValue.compareTo(threshold) <= 0) {
                    throw new IllegalArgumentException("overvoltage value must exceed its configured threshold");
                }
                requireNoRecovery();
            }
            case OVERLOAD -> {
                requireThresholdPair(threshold, eventValue);
                if (eventValue.compareTo(threshold) <= 0) {
                    throw new IllegalArgumentException("overload value must exceed its configured threshold");
                }
                requireNoRecovery();
            }
            case TAMPER -> {
                if (threshold != null || eventValue != null) {
                    throw new IllegalArgumentException("tamper events do not override electrical measurements");
                }
                requireNoRecovery();
            }
            case LAST_GASP -> {
                if (threshold != null || eventValue != null) {
                    throw new IllegalArgumentException("last-gasp events do not use a threshold pair");
                }
                if (recoverySampleOrdinal == null) {
                    if (recoveryEventCode != null) {
                        throw new IllegalArgumentException("a last-gasp recovery code requires a recovery ordinal");
                    }
                } else {
                    if (recoverySampleOrdinal <= sampleOrdinal) {
                        throw new IllegalArgumentException("last-gasp recovery must follow the event sample");
                    }
                    Objects.requireNonNull(recoveryEventCode, "recoveryEventCode");
                    if (recoveryEventCode.isBlank()) {
                        throw new IllegalArgumentException("recoveryEventCode must be caller-defined and non-blank");
                    }
                }
                Objects.requireNonNull(outageActivePower, "outageActivePower");
            }
        }
    }

    public static CriticalTelemetryScenario voltageDrop(
            int ordinal, String code, BigDecimal threshold, BigDecimal measuredVoltage) {
        return new CriticalTelemetryScenario(ordinal, Kind.VOLTAGE_DROP, code, threshold, measuredVoltage,
                null, null, null);
    }

    public static CriticalTelemetryScenario overload(
            int ordinal, String code, BigDecimal threshold, BigDecimal measuredPower) {
        return new CriticalTelemetryScenario(ordinal, Kind.OVERLOAD, code, threshold, measuredPower,
                null, null, null);
    }

    public static CriticalTelemetryScenario tamper(int ordinal, String code) {
        return new CriticalTelemetryScenario(ordinal, Kind.TAMPER, code, null, null, null, null, null);
    }

    public static CriticalTelemetryScenario overvoltage(
            int ordinal, String code, BigDecimal threshold, BigDecimal measuredVoltage) {
        return new CriticalTelemetryScenario(ordinal, Kind.OVERVOLTAGE, code, threshold, measuredVoltage,
                null, null, null);
    }

    /** The explicit outage power is integrated while intermediate telemetry is suppressed. */
    public static CriticalTelemetryScenario lastGasp(
            int ordinal, String code, int recoveryOrdinal, String recoveryCode, BigDecimal outageActivePower) {
        return new CriticalTelemetryScenario(ordinal, Kind.LAST_GASP, code, null, null,
                recoveryOrdinal, recoveryCode, outageActivePower);
    }

    /** A final last-gasp sample may have no recovery reading within this agenda. */
    public static CriticalTelemetryScenario lastGasp(
            int ordinal, String code, BigDecimal outageActivePower) {
        return new CriticalTelemetryScenario(ordinal, Kind.LAST_GASP, code, null, null,
                null, null, outageActivePower);
    }

    private void requireNoRecovery() {
        if (recoverySampleOrdinal != null || recoveryEventCode != null || outageActivePower != null) {
            throw new IllegalArgumentException("only last-gasp scenarios may define recovery parameters");
        }
    }

    private static void requireThresholdPair(BigDecimal threshold, BigDecimal eventValue) {
        Objects.requireNonNull(threshold, "threshold");
        Objects.requireNonNull(eventValue, "eventValue");
    }

    public enum Kind {
        VOLTAGE_DROP,
        OVERLOAD,
        LAST_GASP,
        TAMPER,
        OVERVOLTAGE
    }
}
