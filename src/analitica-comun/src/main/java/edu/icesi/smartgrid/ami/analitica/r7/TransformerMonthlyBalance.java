package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Set;
import java.util.Objects;

/** Resultado-modelo: valida coherencia; no calcula ni redondea valores. */
public record TransformerMonthlyBalance(TransformerId transformerId, CircuitId circuitId, YearMonth month,
                                        BigDecimal macroKwh, BigDecimal smartKwh, BigDecimal lossKwh,
                                        BigDecimal lossPct, int expectedSmartMeterCount,
                                        int observedSmartMeterCount, BigDecimal coverageFraction,
                                        BalanceQualityStatus qualityStatus, Set<QualityFlag> qualityFlags,
                                        EnergyClassification classification) {
    public TransformerMonthlyBalance {
        Objects.requireNonNull(transformerId, "transformerId is required");
        Objects.requireNonNull(circuitId, "circuitId is required");
        Objects.requireNonNull(month, "month is required");
        qualityFlags = DomainValidation.immutableFlags(qualityFlags);
        DomainValidation.validateBalance(expectedSmartMeterCount, observedSmartMeterCount, coverageFraction,
                macroKwh, smartKwh, lossKwh, lossPct, qualityStatus, qualityFlags, classification);
    }
}
