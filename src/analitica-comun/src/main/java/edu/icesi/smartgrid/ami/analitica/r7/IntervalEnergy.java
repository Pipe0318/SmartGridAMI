package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Energy already integrated over the explicitly stated half-open interval. */
public record IntervalEnergy(MeterId deviceId, Instant startInclusive, Instant endExclusive,
                             BigDecimal energy, EnergySourceUnit unit,
                             String sourceRecordId) implements EnergyObservation {
    public IntervalEnergy {
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(startInclusive, "startInclusive is required");
        Objects.requireNonNull(endExclusive, "endExclusive is required");
        Objects.requireNonNull(energy, "energy is required");
        Objects.requireNonNull(unit, "unit is required");
        sourceRecordId = DomainValidation.token(sourceRecordId, "sourceRecordId");
        if (!unit.isEnergyUnit()) {
            throw new IllegalArgumentException("interval energy requires an energy unit");
        }
        if (!startInclusive.isBefore(endExclusive)) {
            throw new IllegalArgumentException("energy interval must have positive duration");
        }
    }
}
