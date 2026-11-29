package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.Duration;
import java.util.Objects;

/** Explicit integration method and maximum gap for instantaneous power samples. */
public record PowerSamplingPolicy(PowerIntegrationMethod method, Duration maximumSampleGap) {
    public PowerSamplingPolicy {
        Objects.requireNonNull(method, "method is required");
        Objects.requireNonNull(maximumSampleGap, "maximumSampleGap is required");
        if (maximumSampleGap.isZero() || maximumSampleGap.isNegative()) {
            throw new IllegalArgumentException("maximumSampleGap must be positive");
        }
    }
}
