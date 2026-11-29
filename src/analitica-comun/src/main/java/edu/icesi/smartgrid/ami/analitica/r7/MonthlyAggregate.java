package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;

/** Monthly total with an explicit source completeness assertion. */
public record MonthlyAggregate(MeterId deviceId, YearMonth month, BigDecimal energy,
                               EnergySourceUnit unit, String sourceRecordId,
                               boolean complete) implements EnergyObservation {
    public MonthlyAggregate {
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(month, "month is required");
        Objects.requireNonNull(energy, "energy is required");
        Objects.requireNonNull(unit, "unit is required");
        sourceRecordId = DomainValidation.token(sourceRecordId, "sourceRecordId");
        if (!unit.isEnergyUnit()) {
            throw new IllegalArgumentException("monthly aggregate requires an energy unit");
        }
    }
}
