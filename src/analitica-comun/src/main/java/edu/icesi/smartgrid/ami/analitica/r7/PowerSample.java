package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Instantaneous power sample; usable only with an explicitly versioned integration policy. */
public record PowerSample(MeterId deviceId, Instant observedAt, BigDecimal power,
                          EnergySourceUnit unit, String sourceRecordId) implements EnergyObservation {
    public PowerSample {
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(observedAt, "observedAt is required");
        Objects.requireNonNull(power, "power is required");
        Objects.requireNonNull(unit, "unit is required");
        sourceRecordId = DomainValidation.token(sourceRecordId, "sourceRecordId");
        if (!unit.isPowerUnit()) {
            throw new IllegalArgumentException("power sample requires a power unit");
        }
    }
}
