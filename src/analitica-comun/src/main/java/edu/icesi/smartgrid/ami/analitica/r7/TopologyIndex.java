package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/** Immutable lookup indexes built for one concrete topology snapshot. */
public final class TopologyIndex {
    private static final Comparator<TopologyAssociation> BY_START =
            Comparator.comparing(TopologyAssociation::effectiveFromInclusive)
                    .thenComparing(association -> association.effectiveToExclusive().orElse(Instant.MAX))
                    .thenComparing(association -> association.id().value());
    private static final Comparator<TopologyAssociation> GLOBAL_TIME_ORDER =
            BY_START.thenComparing(association -> association.meterId().value())
                    .thenComparing(association -> association.transformerId().value());

    private final TopologySnapshot snapshot;
    private final TopologyVersion topologyVersion;
    private final Map<CircuitId, Circuit> circuitsById;
    private final Map<TransformerId, Transformer> transformersById;
    private final Map<MeterId, SmartMeter> smartMetersById;
    private final Map<MeterId, MacroMeter> macroMetersById;
    private final Map<AssociationId, TopologyAssociation> associationsById;
    private final Map<MeterId, List<TopologyAssociation>> associationsByMeter;
    private final Map<TransformerId, AssociationHistory> associationsByTransformer;
    private final Map<CircuitId, List<Transformer>> transformersByCircuit;
    private final List<Circuit> circuitsOrdered;
    private final List<Transformer> transformersOrdered;
    private final List<TopologyAssociation> associationsOrderedByTime;

    private TopologyIndex(TopologySnapshot snapshot) {
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot is required");
        this.topologyVersion = snapshot.topologyVersion();
        this.circuitsById = index(snapshot.circuits(), Circuit::id);
        this.transformersById = index(snapshot.transformers(), Transformer::id);
        this.smartMetersById = index(snapshot.smartMeters(), SmartMeter::id);
        this.macroMetersById = index(snapshot.macroMeters(), MacroMeter::id);
        this.associationsById = index(snapshot.associations(), TopologyAssociation::id);

        Map<MeterId, List<TopologyAssociation>> meterGroups = new HashMap<>();
        Map<TransformerId, List<TopologyAssociation>> transformerGroups = new HashMap<>();
        Map<CircuitId, List<Transformer>> circuitGroups = new HashMap<>();
        for (TopologyAssociation association : snapshot.associations()) {
            meterGroups.computeIfAbsent(association.meterId(), ignored -> new ArrayList<>()).add(association);
            transformerGroups.computeIfAbsent(association.transformerId(), ignored -> new ArrayList<>())
                    .add(association);
        }
        for (Transformer transformer : snapshot.transformers()) {
            circuitGroups.computeIfAbsent(transformer.circuitId(), ignored -> new ArrayList<>()).add(transformer);
        }
        this.associationsByMeter = freezeSortedGroups(meterGroups);
        this.associationsByTransformer = freezeTransformerAssociationGroups(transformerGroups);
        this.transformersByCircuit = freezeTransformerGroups(circuitGroups);
        this.circuitsOrdered = snapshot.circuits().stream()
                .sorted(Comparator.comparing(circuit -> circuit.id().value())).toList();
        this.transformersOrdered = snapshot.transformers().stream()
                .sorted(Comparator.comparing(transformer -> transformer.id().value())).toList();
        this.associationsOrderedByTime = snapshot.associations().stream().sorted(GLOBAL_TIME_ORDER).toList();
    }

    /** Builds an immutable index for this snapshot; callers should retain and reuse it. */
    public static TopologyIndex forSnapshot(TopologySnapshot snapshot) {
        return new TopologyIndex(snapshot);
    }

    public TopologyVersion topologyVersion() { return topologyVersion; }
    public List<Circuit> circuitsOrdered() { return circuitsOrdered; }
    public List<Transformer> transformersOrdered() { return transformersOrdered; }

    public Optional<Circuit> circuit(CircuitId id) {
        return Optional.ofNullable(circuitsById.get(Objects.requireNonNull(id, "circuit ID is required")));
    }

    public Optional<Transformer> transformer(TransformerId id) {
        return Optional.ofNullable(transformersById.get(Objects.requireNonNull(id, "transformer ID is required")));
    }

    public Optional<SmartMeter> smartMeter(MeterId id) {
        return Optional.ofNullable(smartMetersById.get(Objects.requireNonNull(id, "meter ID is required")));
    }

    public Optional<MacroMeter> macroMeter(MeterId id) {
        return Optional.ofNullable(macroMetersById.get(Objects.requireNonNull(id, "meter ID is required")));
    }

    public Optional<TopologyAssociation> association(AssociationId id) {
        return Optional.ofNullable(associationsById.get(Objects.requireNonNull(id, "association ID is required")));
    }

    public List<TopologyAssociation> associationsForMeter(MeterId id) {
        return associationsByMeter.getOrDefault(Objects.requireNonNull(id, "meter ID is required"), List.of());
    }

    /** Queries non-overlapping assignments in O(log k + r), where k is this meter's history and r the matches. */
    public List<TopologyAssociation> associationsForMeterDuring(MeterId id, Instant startInclusive,
                                                                 Instant endExclusive) {
        requirePositiveQueryRange(startInclusive, endExclusive);
        List<TopologyAssociation> history = associationsForMeter(id);
        int first = lowerBoundEndAfter(history, startInclusive);
        int limit = lowerBoundStartAtOrAfter(history, endExclusive);
        List<TopologyAssociation> matches = new ArrayList<>(Math.max(0, limit - first));
        for (int i = first; i < limit; i++) {
            TopologyAssociation association = history.get(i);
            if (association.intersects(startInclusive, endExclusive)) matches.add(association);
        }
        return List.copyOf(matches);
    }

    /** Returns assignments for one transformer only, in deterministic temporal order. */
    public List<TopologyAssociation> associationsForTransformer(TransformerId id) {
        AssociationHistory history = associationsByTransformer.get(
                Objects.requireNonNull(id, "transformer ID is required"));
        return history == null ? List.of() : history.associations();
    }

    /** Queries one transformer's history, avoiding scans of unrelated transformers. */
    public List<TopologyAssociation> associationsForTransformerDuring(TransformerId id, Instant startInclusive,
                                                                      Instant endExclusive) {
        requirePositiveQueryRange(startInclusive, endExclusive);
        AssociationHistory history = associationsByTransformer.get(
                Objects.requireNonNull(id, "transformer ID is required"));
        return history == null ? List.of() : history.during(startInclusive, endExclusive);
    }

    public List<MeterId> smartMeterIdsForTransformerDuring(TransformerId id, Instant startInclusive,
                                                           Instant endExclusive) {
        TreeSet<MeterId> meterIds = new TreeSet<>(Comparator.comparing(MeterId::value));
        associationsForTransformerDuring(id, startInclusive, endExclusive).stream()
                .filter(association -> association.meterKind() == MeterKind.SMART_METER)
                .map(TopologyAssociation::meterId).forEach(meterIds::add);
        return List.copyOf(meterIds);
    }

    public List<Transformer> transformersForCircuit(CircuitId id) {
        return transformersByCircuit.getOrDefault(Objects.requireNonNull(id, "circuit ID is required"), List.of());
    }

    public List<TopologyAssociation> associationsOrderedByTime() { return associationsOrderedByTime; }

    boolean isFor(TopologySnapshot candidate) {
        return snapshot == candidate && topologyVersion.equals(candidate.topologyVersion());
    }

    private static void requirePositiveQueryRange(Instant startInclusive, Instant endExclusive) {
        Objects.requireNonNull(startInclusive, "query start is required");
        Objects.requireNonNull(endExclusive, "query end is required");
        if (!startInclusive.isBefore(endExclusive)) {
            throw new IllegalArgumentException("query interval must have positive duration");
        }
    }

    private static int lowerBoundEndAfter(List<TopologyAssociation> sorted, Instant instant) {
        int low = 0;
        int high = sorted.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            Optional<Instant> end = sorted.get(middle).effectiveToExclusive();
            if (end.isEmpty() || end.orElseThrow().isAfter(instant)) high = middle;
            else low = middle + 1;
        }
        return low;
    }

    private static int lowerBoundStartAtOrAfter(List<TopologyAssociation> sorted, Instant instant) {
        int low = 0;
        int high = sorted.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (sorted.get(middle).effectiveFromInclusive().isBefore(instant)) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    private static <K, V> Map<K, V> index(List<V> values, java.util.function.Function<V, K> keyOf) {
        Map<K, V> result = new HashMap<>(capacity(values.size()));
        values.forEach(value -> result.put(keyOf.apply(value), value));
        return Map.copyOf(result);
    }

    private static <K> Map<K, List<TopologyAssociation>> freezeSortedGroups(
            Map<K, List<TopologyAssociation>> groups) {
        Map<K, List<TopologyAssociation>> frozen = new HashMap<>(capacity(groups.size()));
        groups.forEach((key, values) -> frozen.put(key, values.stream().sorted(BY_START).toList()));
        return Map.copyOf(frozen);
    }

    private static Map<TransformerId, AssociationHistory> freezeTransformerAssociationGroups(
            Map<TransformerId, List<TopologyAssociation>> groups) {
        Map<TransformerId, AssociationHistory> frozen = new HashMap<>(capacity(groups.size()));
        groups.forEach((key, values) -> frozen.put(key, new AssociationHistory(values.stream()
                .sorted(BY_START).toList())));
        return Map.copyOf(frozen);
    }

    private static Map<CircuitId, List<Transformer>> freezeTransformerGroups(
            Map<CircuitId, List<Transformer>> groups) {
        Map<CircuitId, List<Transformer>> frozen = new HashMap<>(capacity(groups.size()));
        groups.forEach((key, values) -> frozen.put(key, values.stream()
                .sorted(Comparator.comparing(transformer -> transformer.id().value())).toList()));
        return Map.copyOf(frozen);
    }

    private static int capacity(int size) {
        return size < 3 ? size + 1 : (int) Math.ceil(size / 0.75d);
    }

    /** Start-sorted history with a max-end tree for output-sensitive overlap queries. */
    private static final class AssociationHistory {
        private final List<TopologyAssociation> associations;
        private final Instant[] maximumFiniteEndTree;
        private final boolean[] hasUnboundedEndTree;

        private AssociationHistory(List<TopologyAssociation> associations) {
            this.associations = List.copyOf(associations);
            int treeSize = Math.max(1, Math.multiplyExact(4, associations.size()));
            this.maximumFiniteEndTree = new Instant[treeSize];
            this.hasUnboundedEndTree = new boolean[treeSize];
            if (!associations.isEmpty()) buildTree(1, 0, associations.size());
        }

        private List<TopologyAssociation> associations() {
            return associations;
        }

        private List<TopologyAssociation> during(Instant startInclusive, Instant endExclusive) {
            int limit = lowerBoundStartAtOrAfter(associations, endExclusive);
            List<TopologyAssociation> matches = new ArrayList<>();
            if (limit > 0) collectOverlaps(1, 0, associations.size(), limit,
                    startInclusive, endExclusive, matches);
            return List.copyOf(matches);
        }

        private void buildTree(int node, int fromInclusive, int toExclusive) {
            if (toExclusive - fromInclusive == 1) {
                Optional<Instant> end = associations.get(fromInclusive).effectiveToExclusive();
                if (end.isPresent()) maximumFiniteEndTree[node] = end.orElseThrow();
                else hasUnboundedEndTree[node] = true;
                return;
            }
            int middle = (fromInclusive + toExclusive) >>> 1;
            buildTree(node * 2, fromInclusive, middle);
            buildTree(node * 2 + 1, middle, toExclusive);
            Instant leftMaximum = maximumFiniteEndTree[node * 2];
            Instant rightMaximum = maximumFiniteEndTree[node * 2 + 1];
            if (leftMaximum == null) maximumFiniteEndTree[node] = rightMaximum;
            else if (rightMaximum == null || leftMaximum.isAfter(rightMaximum)) {
                maximumFiniteEndTree[node] = leftMaximum;
            } else maximumFiniteEndTree[node] = rightMaximum;
            hasUnboundedEndTree[node] = hasUnboundedEndTree[node * 2]
                    || hasUnboundedEndTree[node * 2 + 1];
        }

        private void collectOverlaps(int node, int fromInclusive, int toExclusive, int limit,
                                     Instant startInclusive, Instant endExclusive,
                                     List<TopologyAssociation> matches) {
            if (fromInclusive >= limit || !hasUnboundedEndTree[node]
                    && (maximumFiniteEndTree[node] == null
                    || !maximumFiniteEndTree[node].isAfter(startInclusive))) return;
            if (toExclusive - fromInclusive == 1) {
                TopologyAssociation association = associations.get(fromInclusive);
                if (association.intersects(startInclusive, endExclusive)) matches.add(association);
                return;
            }
            int middle = (fromInclusive + toExclusive) >>> 1;
            collectOverlaps(node * 2, fromInclusive, middle, limit,
                    startInclusive, endExclusive, matches);
            collectOverlaps(node * 2 + 1, middle, toExclusive, limit,
                    startInclusive, endExclusive, matches);
        }
    }
}
