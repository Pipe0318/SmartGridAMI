package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.util.Objects;

/** Explicit register modulus and source unit required before a rollover can be applied. */
public record CounterRolloverPolicy(BigDecimal modulus, int maximumRolloversPerTransition) {
    public CounterRolloverPolicy {
        Objects.requireNonNull(modulus, "modulus is required");
        if (modulus.signum() <= 0) {
            throw new IllegalArgumentException("modulus must be positive");
        }
        if (maximumRolloversPerTransition < 1) {
            throw new IllegalArgumentException("maximumRolloversPerTransition must be positive");
        }
    }
}
