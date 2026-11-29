package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;
import java.util.Optional;

/** Explicit, versioned source semantics for one bounded normalization partition. */
public record EnergyNormalizationPolicy(NormalizationPolicyVersion policyVersion,
                                        NormalizationStrategy strategy,
                                        EnergySourceUnit sourceUnit,
                                        Optional<CounterRolloverPolicy> rolloverPolicy,
                                        Optional<PowerSamplingPolicy> powerSamplingPolicy) {
    public EnergyNormalizationPolicy {
        Objects.requireNonNull(policyVersion, "policyVersion is required");
        Objects.requireNonNull(strategy, "strategy is required");
        Objects.requireNonNull(sourceUnit, "sourceUnit is required");
        rolloverPolicy = Objects.requireNonNull(rolloverPolicy, "rolloverPolicy Optional is required");
        powerSamplingPolicy = Objects.requireNonNull(powerSamplingPolicy, "powerSamplingPolicy Optional is required");
        boolean energyStrategy = strategy == NormalizationStrategy.CUMULATIVE_COUNTER
                || strategy == NormalizationStrategy.INTERVAL_ENERGY
                || strategy == NormalizationStrategy.MONTHLY_AGGREGATE;
        if (energyStrategy != sourceUnit.isEnergyUnit()) {
            throw new IllegalArgumentException("sourceUnit does not match the declared normalization strategy");
        }
        if ((strategy == NormalizationStrategy.POWER_INTERVAL || strategy == NormalizationStrategy.POWER_SAMPLES)
                != sourceUnit.isPowerUnit()) {
            throw new IllegalArgumentException("power strategies require an explicit power unit");
        }
        if (rolloverPolicy.isPresent() && strategy != NormalizationStrategy.CUMULATIVE_COUNTER) {
            throw new IllegalArgumentException("rollover policy only applies to cumulative counters");
        }
        if (powerSamplingPolicy.isPresent() && strategy != NormalizationStrategy.POWER_SAMPLES) {
            throw new IllegalArgumentException("sample integration policy only applies to power samples");
        }
        if (strategy == NormalizationStrategy.POWER_SAMPLES && powerSamplingPolicy.isEmpty()) {
            throw new IllegalArgumentException("instantaneous power samples require an explicit integration policy");
        }
    }
}
