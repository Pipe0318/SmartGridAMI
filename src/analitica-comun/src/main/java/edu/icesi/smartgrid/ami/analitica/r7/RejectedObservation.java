package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

/** Quarantined input retained verbatim as an immutable logical observation. */
public record RejectedObservation(EnergyObservation observation,
                                  NormalizationRejectionReason reason) {
    public RejectedObservation {
        Objects.requireNonNull(observation, "observation is required");
        Objects.requireNonNull(reason, "reason is required");
    }
}
