package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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

        for (int left = 0; left < associations.size(); left++) {
            TopologyAssociation a = associations.get(left);
            for (int right = left + 1; right < associations.size(); right++) {
                TopologyAssociation b = associations.get(right);
                boolean sameMeter = a.meterId().equals(b.meterId());
                boolean competingMacroForTransformer = a.meterKind() == MeterKind.TRANSFORMER_MACRO_METER
                        && b.meterKind() == MeterKind.TRANSFORMER_MACRO_METER
                        && a.transformerId().equals(b.transformerId());
                if (a.overlaps(b) && (sameMeter || competingMacroForTransformer)) {
                    throw new IllegalArgumentException("overlapping topology associations are ambiguous: " + a.id().value() + ", " + b.id().value());
                }
            }
        }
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
