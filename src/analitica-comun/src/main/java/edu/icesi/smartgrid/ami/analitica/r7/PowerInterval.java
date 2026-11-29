package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Average power explicitly reported for a full interval; no interpolation is implied. */
public record PowerInterval(MeterId deviceId, Instant startInclusive, Instant endExclusive,
                            BigDecimal averagePower, EnergySourceUnit unit,
                            String sourceRecordId) implements EnergyObservation {
    public PowerInterval {
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(startInclusive, "startInclusive is required");
        Objects.requireNonNull(endExclusive, "endExclusive is required");
        Objects.requireNonNull(averagePower, "averagePower is required");
        Objects.requireNonNull(unit, "unit is required");
        sourceRecordId = DomainValidation.token(sourceRecordId, "sourceRecordId");
        if (!unit.isPowerUnit()) {
            throw new IllegalArgumentException("power interval requires a power unit");
        }
        if (!startInclusive.isBefore(endExclusive)) {
            throw new IllegalArgumentException("power interval must have positive duration");
        }
    }
}
