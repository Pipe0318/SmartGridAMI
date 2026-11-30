package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** A cumulative register value. Transition/reset evidence is explicit input, never inferred. */
public record CumulativeReading(MeterId deviceId, Instant observedAt, BigDecimal registerValue,
                                EnergySourceUnit unit, String sourceRecordId,
                                CounterReadingPhase phase, CounterTransitionKind transitionFromPrevious,
                                int rolloversSincePrevious) implements EnergyObservation {
    public CumulativeReading {
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(observedAt, "observedAt is required");
        Objects.requireNonNull(registerValue, "registerValue is required");
        Objects.requireNonNull(unit, "unit is required");
        sourceRecordId = DomainValidation.token(sourceRecordId, "sourceRecordId");
        Objects.requireNonNull(phase, "phase is required");
        Objects.requireNonNull(transitionFromPrevious, "transitionFromPrevious is required");
        if (!unit.isEnergyUnit()) {
            throw new IllegalArgumentException("cumulative register requires an energy unit");
        }
        if (rolloversSincePrevious < 0) {
            throw new IllegalArgumentException("rolloversSincePrevious cannot be negative");
        }
    }
}
