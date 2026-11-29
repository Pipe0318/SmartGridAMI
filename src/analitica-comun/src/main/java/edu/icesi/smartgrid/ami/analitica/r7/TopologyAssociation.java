package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Asociación semiabierta [effectiveFromInclusive, effectiveToExclusive); fin vacío significa sin límite superior conocido. */
public record TopologyAssociation(AssociationId id, MeterId meterId, MeterKind meterKind,
                                  TransformerId transformerId, Instant effectiveFromInclusive,
                                  Optional<Instant> effectiveToExclusive) {
    public TopologyAssociation {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(meterId, "meterId is required");
        Objects.requireNonNull(meterKind, "meterKind is required");
        Objects.requireNonNull(transformerId, "transformerId is required");
        Objects.requireNonNull(effectiveFromInclusive, "effectiveFromInclusive is required");
        Objects.requireNonNull(effectiveToExclusive, "effectiveToExclusive Optional is required");
        effectiveToExclusive.ifPresent(end -> {
            if (!effectiveFromInclusive.isBefore(end)) {
                throw new IllegalArgumentException("association interval must have positive duration");
            }
        });
    }

    public boolean overlaps(TopologyAssociation other) {
        Objects.requireNonNull(other, "other is required");
        boolean thisBeforeOtherEnd = other.effectiveToExclusive()
                .map(end -> effectiveFromInclusive.isBefore(end)).orElse(true);
        boolean otherBeforeThisEnd = effectiveToExclusive
                .map(end -> other.effectiveFromInclusive().isBefore(end)).orElse(true);
        return thisBeforeOtherEnd && otherBeforeThisEnd;
    }

    public boolean intersects(Instant intervalStartInclusive, Instant intervalEndExclusive) {
        Objects.requireNonNull(intervalStartInclusive, "intervalStartInclusive is required");
        Objects.requireNonNull(intervalEndExclusive, "intervalEndExclusive is required");
        if (!intervalStartInclusive.isBefore(intervalEndExclusive)) {
            throw new IllegalArgumentException("query interval must have positive duration");
        }
        boolean thisBeforeQueryEnd = effectiveFromInclusive.isBefore(intervalEndExclusive);
        boolean queryBeforeThisEnd = effectiveToExclusive
                .map(end -> intervalStartInclusive.isBefore(end)).orElse(true);
        return thisBeforeQueryEnd && queryBeforeThisEnd;
    }
}
