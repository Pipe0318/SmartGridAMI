package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Todos los parámetros son explícitos; no se ofrecen umbrales ni escala predeterminados. */
public record R7Policy(R7PolicyVersion policyVersion, BigDecimal minimumCoverageFraction,
                       BigDecimal lossThresholdPct, int consecutiveMonths,
                       int percentageScale, RoundingMode roundingMode) {
    public R7Policy {
        Objects.requireNonNull(policyVersion, "policyVersion is required");
        Objects.requireNonNull(minimumCoverageFraction, "minimumCoverageFraction is required");
        Objects.requireNonNull(lossThresholdPct, "lossThresholdPct is required");
        Objects.requireNonNull(roundingMode, "roundingMode is required");
        if (minimumCoverageFraction.signum() <= 0 || minimumCoverageFraction.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("minimumCoverageFraction must be in (0, 1]");
        }
        if (lossThresholdPct.signum() < 0) {
            throw new IllegalArgumentException("lossThresholdPct cannot be negative");
        }
        if (consecutiveMonths < 1) {
            throw new IllegalArgumentException("consecutiveMonths must be positive");
        }
        if (percentageScale < 0) {
            throw new IllegalArgumentException("percentageScale cannot be negative");
        }
    }
}
