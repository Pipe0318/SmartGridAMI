package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.util.Objects;

/** Shared decimal operations used by monthly transformer and circuit balances. */
final class BalanceMath {
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private BalanceMath() { }

    static BigDecimal percentage(BigDecimal lossKwh, BigDecimal macroKwh, R7Policy policy) {
        Objects.requireNonNull(lossKwh, "lossKwh is required");
        Objects.requireNonNull(macroKwh, "macroKwh is required");
        Objects.requireNonNull(policy, "policy is required");
        if (macroKwh.signum() <= 0) {
            throw new IllegalArgumentException("percentage requires a positive macro energy");
        }
        return lossKwh.multiply(ONE_HUNDRED).divide(macroKwh,
                policy.percentageScale(), policy.roundingMode());
    }
}
