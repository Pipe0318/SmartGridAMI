package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Set;
import java.util.Objects;

/** Resultado-modelo de circuito; su consolidación algebraica se implementará en T06. */
public record CircuitMonthlyBalance(CircuitId circuitId, YearMonth month,
                                    BigDecimal macroKwh, BigDecimal smartKwh, BigDecimal lossKwh,
                                    BigDecimal lossPct, int expectedTransformerCount,
                                    int observedTransformerCount, BigDecimal coverageFraction,
                                    BalanceQualityStatus qualityStatus, Set<QualityFlag> qualityFlags,
                                    EnergyClassification classification) {
    public CircuitMonthlyBalance {
        Objects.requireNonNull(circuitId, "circuitId is required");
        Objects.requireNonNull(month, "month is required");
        qualityFlags = DomainValidation.immutableFlags(qualityFlags);
        DomainValidation.validateBalance(expectedTransformerCount, observedTransformerCount, coverageFraction,
                macroKwh, smartKwh, lossKwh, lossPct, qualityStatus, qualityFlags, classification);
    }
}
