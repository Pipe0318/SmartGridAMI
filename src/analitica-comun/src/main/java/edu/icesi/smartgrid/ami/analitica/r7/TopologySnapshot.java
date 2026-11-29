package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Snapshot inmutable de entidades y asociaciones; no consulta C6 ni resuelve períodos. */
public record TopologySnapshot(TopologyVersion topologyVersion, List<Circuit> circuits,
                               List<Transformer> transformers, List<MacroMeter> macroMeters,
                               List<SmartMeter> smartMeters, List<TopologyAssociation> associations) {
    public TopologySnapshot {
        Objects.requireNonNull(topologyVersion, "topologyVersion is required");
        circuits = List.copyOf(Objects.requireNonNull(circuits, "circuits is required"));
        transformers = List.copyOf(Objects.requireNonNull(transformers, "transformers is required"));
        macroMeters = List.copyOf(Objects.requireNonNull(macroMeters, "macroMeters is required"));
        smartMeters = List.copyOf(Objects.requireNonNull(smartMeters, "smartMeters is required"));
        associations = List.copyOf(Objects.requireNonNull(associations, "associations is required"));
        validateTopology(circuits, transformers, macroMeters, smartMeters, associations);
    }

    private static void validateTopology(List<Circuit> circuits, List<Transformer> transformers, List<MacroMeter> macroMeters,
                                         List<SmartMeter> smartMeters, List<TopologyAssociation> associations) {
        Set<CircuitId> circuitIds = uniqueIds(circuits.stream().map(Circuit::id).toList(), "circuit");
        Set<TransformerId> transformerIds = uniqueIds(transformers.stream().map(Transformer::id).toList(), "transformer");
        for (Transformer transformer : transformers) {
            if (!circuitIds.contains(transformer.circuitId())) {
                throw new IllegalArgumentException("transformer references an unknown circuit: " + transformer.id().value());
            }
        }

        Set<MeterId> macroIds = uniqueIds(macroMeters.stream().map(MacroMeter::id).toList(), "macro meter");
        Set<MeterId> smartIds = uniqueIds(smartMeters.stream().map(SmartMeter::id).toList(), "smart meter");
        Set<MeterId> allMeterIds = new HashSet<>(macroIds);
        if (smartIds.stream().anyMatch(id -> !allMeterIds.add(id))) {
            throw new IllegalArgumentException("meter IDs must be unique across meter kinds");
        }

        uniqueIds(associations.stream().map(TopologyAssociation::id).toList(), "association");
        for (TopologyAssociation association : associations) {
            if (!transformerIds.contains(association.transformerId())) {
                throw new IllegalArgumentException("association references an unknown transformer: " + association.transformerId().value());
            }
            boolean matchingMeterExists = association.meterKind() == MeterKind.SMART_METER
                    ? smartIds.contains(association.meterId()) : macroIds.contains(association.meterId());
            if (!matchingMeterExists) {
                throw new IllegalArgumentException("association references an unknown meter of the declared kind: " + association.meterId().value());
            }
        }

        validateAssociationOverlaps(associations);
    }

    private static void validateAssociationOverlaps(List<TopologyAssociation> associations) {
        Map<String, List<TopologyAssociation>> byMeterId = new TreeMap<>();
        Map<String, List<TopologyAssociation>> macroByTransformerId = new TreeMap<>();
        for (TopologyAssociation association : associations) {
            byMeterId.computeIfAbsent(association.meterId().value(), ignored -> new ArrayList<>())
                    .add(association);
            if (association.meterKind() == MeterKind.TRANSFORMER_MACRO_METER) {
                macroByTransformerId.computeIfAbsent(association.transformerId().value(),
                        ignored -> new ArrayList<>()).add(association);
            }
        }
        byMeterId.values().forEach(TopologySnapshot::validateNonOverlappingGroup);
        macroByTransformerId.values().forEach(TopologySnapshot::validateNonOverlappingGroup);
    }

    private static void validateNonOverlappingGroup(List<TopologyAssociation> associations) {
        if (associations.size() < 2) return;
        List<TopologyAssociation> sorted = associations.stream()
                .sorted(Comparator.comparing(TopologyAssociation::effectiveFromInclusive)
                        .thenComparing(association -> association.id().value()))
                .toList();
        TopologyAssociation furthestEnding = null;
        for (TopologyAssociation current : sorted) {
            if (furthestEnding != null && intervalsOverlap(furthestEnding, current)) {
                throw new IllegalArgumentException("overlapping topology associations are ambiguous: "
                        + furthestEnding.id().value() + ", " + current.id().value());
            }
            if (furthestEnding == null || endsAfter(current, furthestEnding)) {
                furthestEnding = current;
            }
        }
    }

    private static boolean intervalsOverlap(TopologyAssociation earlier, TopologyAssociation later) {
        return earlier.effectiveToExclusive().isEmpty()
                || later.effectiveFromInclusive().isBefore(earlier.effectiveToExclusive().orElseThrow());
    }

    private static boolean endsAfter(TopologyAssociation candidate, TopologyAssociation currentFurthest) {
        if (candidate.effectiveToExclusive().isEmpty()) return true;
        return currentFurthest.effectiveToExclusive().isPresent()
                && candidate.effectiveToExclusive().orElseThrow()
                .isAfter(currentFurthest.effectiveToExclusive().orElseThrow());
    }

    private static <T> Set<T> uniqueIds(List<T> ids, String kind) {
        Set<T> unique = new HashSet<>();
        for (T id : ids) {
            Objects.requireNonNull(id, kind + " ID is required");
            if (!unique.add(id)) {
                throw new IllegalArgumentException("duplicate " + kind + " ID: " + id);
            }
        }
        return unique;
    }
}
