package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable metadata and reusable topology index for bounded, month-at-a-time R7 processing.
 * The context deliberately retains no normalized energy rows or balance history.
 */
public final class R7ProcessingContext {
    private final DataVersion dataVersion;
    private final TopologyVersion topologyVersion;
    private final NormalizationPolicyVersion normalizationPolicyVersion;
    private final YearMonth firstMonth;
    private final YearMonth lastMonth;
    private final ZoneId reportingZone;
    private final TopologySnapshot topology;
    private final TopologyIndex topologyIndex;
    private final R7Policy policy;

    public R7ProcessingContext(DataVersion dataVersion, TopologyVersion topologyVersion,
                               NormalizationPolicyVersion normalizationPolicyVersion,
                               YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
                               TopologySnapshot topology, R7Policy policy) {
        this(dataVersion, topologyVersion, normalizationPolicyVersion, firstMonth, lastMonth,
                reportingZone, topology, TopologyIndex.forSnapshot(topology), policy);
    }

    /** Reuses an index already built for this exact immutable topology snapshot. */
    public R7ProcessingContext(DataVersion dataVersion, TopologyVersion topologyVersion,
                               NormalizationPolicyVersion normalizationPolicyVersion,
                               YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
                               TopologySnapshot topology, TopologyIndex topologyIndex, R7Policy policy) {
        this.dataVersion = Objects.requireNonNull(dataVersion, "dataVersion is required");
        this.topologyVersion = Objects.requireNonNull(topologyVersion, "topologyVersion is required");
        this.normalizationPolicyVersion = Objects.requireNonNull(normalizationPolicyVersion,
                "normalizationPolicyVersion is required");
        this.firstMonth = Objects.requireNonNull(firstMonth, "firstMonth is required");
        this.lastMonth = Objects.requireNonNull(lastMonth, "lastMonth is required");
        this.reportingZone = Objects.requireNonNull(reportingZone, "reportingZone is required");
        this.topology = Objects.requireNonNull(topology, "topology is required");
        this.topologyIndex = Objects.requireNonNull(topologyIndex, "topologyIndex is required");
        this.policy = Objects.requireNonNull(policy, "policy is required");
        if (firstMonth.isAfter(lastMonth)) {
            throw new IllegalArgumentException("firstMonth must be on or before lastMonth");
        }
        if (!topology.topologyVersion().equals(topologyVersion)
                || !topologyIndex.topologyVersion().equals(topologyVersion)
                || !topologyIndex.isFor(topology)) {
            throw new IllegalArgumentException("topology metadata and index must match the exact snapshot");
        }
    }

    public DataVersion dataVersion() { return dataVersion; }
    public TopologyVersion topologyVersion() { return topologyVersion; }
    public NormalizationPolicyVersion normalizationPolicyVersion() { return normalizationPolicyVersion; }
    public YearMonth firstMonth() { return firstMonth; }
    public YearMonth lastMonth() { return lastMonth; }
    public ZoneId reportingZone() { return reportingZone; }
    public TopologySnapshot topology() { return topology; }
    public TopologyIndex topologyIndex() { return topologyIndex; }
    public R7Policy policy() { return policy; }

    /** Creates one bounded device-month request and reuses this context's index and metadata. */
    public NormalizationRequest normalizationRequest(MeterId deviceId, MeterKind meterKind,
                                                    YearMonth month,
                                                    EnergyNormalizationPolicy sourcePolicy,
                                                    Collection<? extends EnergyObservation> observations) {
        requireMonth(month);
        Objects.requireNonNull(sourcePolicy, "sourcePolicy is required");
        if (!sourcePolicy.policyVersion().equals(normalizationPolicyVersion)) {
            throw new IllegalArgumentException("source policy version does not match this processing context");
        }
        return new NormalizationRequest(dataVersion, deviceId, meterKind, month, reportingZone,
                topology, policy, sourcePolicy, List.copyOf(observations), topologyIndex);
    }

    public NormalizationResult normalize(MeterId deviceId, MeterKind meterKind, YearMonth month,
                                         EnergyNormalizationPolicy sourcePolicy,
                                         Collection<? extends EnergyObservation> observations) {
        return new MonthlyEnergyNormalizer().normalize(normalizationRequest(
                deviceId, meterKind, month, sourcePolicy, observations));
    }

    /** Calculates a single transformer-month from authentic normalized device-month partitions. */
    public TransformerBalancePartition balanceTransformer(TransformerId transformerId, YearMonth month,
                                                           Collection<NormalizationResult> partitions) {
        requireMonth(month);
        List<NormalizationResult> checked = validatePartitions(partitions, month);
        Transformer transformer = topologyIndex.transformer(transformerId)
                .orElseThrow(() -> new IllegalArgumentException("transformer is absent from this topology"));
        return balanceTransformerValidated(transformer, month,
                normalizedRowsForTransformer(checked, transformerId));
    }

    /** Calculates every transformer-month result after grouping the month's rows once. */
    public List<TransformerBalancePartition> balanceTransformers(YearMonth month,
                                                                  Collection<NormalizationResult> partitions) {
        requireMonth(month);
        List<NormalizationResult> checked = validatePartitions(partitions, month);
        Map<TransformerId, List<MonthlyEnergy>> rowsByTransformer = normalizedRowsByTransformer(checked);
        return topologyIndex.transformersOrdered().stream()
                .map(transformer -> balanceTransformerValidated(transformer, month,
                        rowsByTransformer.getOrDefault(transformer.id(), List.of())))
                .toList();
    }

    private TransformerBalancePartition balanceTransformerValidated(Transformer transformer, YearMonth month,
                                                                      List<MonthlyEnergy> normalizedRows) {
        TransformerBalanceInput input = transformerInput(transformer, month, normalizedRows);
        SmartMeterPopulationEvidence evidence = input.expectedSmartMeterIds().isEmpty()
                ? SmartMeterPopulationEvidence.UNCONFIRMED
                : SmartMeterPopulationEvidence.NOT_APPLICABLE;
        TransformerMonthlyBalance balance = new TransformerMonthlyBalanceCalculator().calculate(
                input, topologyIndex, policy, reportingZone, evidence);
        return new TransformerBalancePartition(this, balance);
    }

    /** Calculates one circuit-month without creating an annual R7Request or annual row collection. */
    public CircuitBalancePartition balanceCircuit(CircuitId circuitId, YearMonth month,
                                                  Collection<NormalizationResult> partitions) {
        requireMonth(month);
        List<NormalizationResult> checked = validatePartitions(partitions, month);
        Circuit circuit = topologyIndex.circuit(circuitId)
                .orElseThrow(() -> new IllegalArgumentException("circuit is absent from this topology"));
        List<Transformer> transformers = topologyIndex.transformersForCircuit(circuitId);
        Map<TransformerId, List<MonthlyEnergy>> rowsByTransformer = normalizedRowsByTransformer(checked);
        return balanceCircuitValidated(circuit, month, transformers, rowsByTransformer);
    }

    /** Calculates every circuit-month after validating and grouping the month's rows once. */
    public List<CircuitBalancePartition> balanceCircuits(YearMonth month,
                                                        Collection<NormalizationResult> partitions) {
        requireMonth(month);
        List<NormalizationResult> checked = validatePartitions(partitions, month);
        Map<TransformerId, List<MonthlyEnergy>> rowsByTransformer = normalizedRowsByTransformer(checked);
        return topologyIndex.circuitsOrdered().stream()
                .map(circuit -> balanceCircuitValidated(circuit, month,
                        topologyIndex.transformersForCircuit(circuit.id()), rowsByTransformer))
                .toList();
    }

    private CircuitBalancePartition balanceCircuitValidated(Circuit circuit, YearMonth month,
                                                             List<Transformer> transformers,
                                                             Map<TransformerId, List<MonthlyEnergy>> rowsByTransformer) {
        List<TransformerId> expectedIds = transformers.stream().map(Transformer::id).toList();
        List<TransformerBalanceInput> inputs = transformers.stream()
                .map(transformer -> transformerInput(transformer, month,
                        rowsByTransformer.getOrDefault(transformer.id(), List.of()))).toList();
        CircuitMonthlyBalance balance = new CircuitMonthlyBalanceCalculator().calculate(
                new CircuitBalanceInput(circuit.id(), month, expectedIds, inputs),
                topologyIndex, policy, reportingZone);
        return new CircuitBalancePartition(this, balance);
    }

    /** An explicit missing month that can be fed through the streaming classifier to reset its streak. */
    public TransformerBalancePartition missingTransformer(TransformerId transformerId, YearMonth month) {
        requireMonth(month);
        Transformer transformer = topologyIndex.transformer(transformerId)
                .orElseThrow(() -> new IllegalArgumentException("transformer is absent from this topology"));
        Instant start = month.atDay(1).atStartOfDay(reportingZone).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(reportingZone).toInstant();
        int expected = topologyIndex.smartMeterIdsForTransformerDuring(transformerId, start, end).size();
        return new TransformerBalancePartition(this, new TransformerMonthlyBalance(
                transformerId, transformer.circuitId(), month, null, null, null, null,
                expected, 0, null, BalanceQualityStatus.INCOMPLETE,
                Set.of(QualityFlag.COVERAGE_UNKNOWN), EnergyClassification.NOT_EVALUABLE));
    }

    public CircuitBalancePartition missingCircuit(CircuitId circuitId, YearMonth month) {
        requireMonth(month);
        if (topologyIndex.circuit(circuitId).isEmpty()) {
            throw new IllegalArgumentException("circuit is absent from this topology");
        }
        int expected = topologyIndex.transformersForCircuit(circuitId).size();
        return new CircuitBalancePartition(this, new CircuitMonthlyBalance(circuitId, month,
                null, null, null, null, expected, 0, null,
                BalanceQualityStatus.INCOMPLETE, Set.of(QualityFlag.COVERAGE_UNKNOWN),
                EnergyClassification.NOT_EVALUABLE));
    }

    List<NormalizationResult> validatePartitions(Collection<NormalizationResult> partitions, YearMonth month) {
        Objects.requireNonNull(partitions, "normalization partitions are required");
        Map<PartitionKey, NormalizationResult> unique = new HashMap<>();
        Instant monthStart = month.atDay(1).atStartOfDay(reportingZone).toInstant();
        Instant monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(reportingZone).toInstant();
        for (NormalizationResult result : partitions) {
            Objects.requireNonNull(result, "normalization partition is required");
            if (!result.hasVerifiedProvenance()) {
                throw new IllegalArgumentException("normalization partition lacks authentic provenance");
            }
            NormalizationProvenance provenance = result.provenance();
            if (!provenance.dataVersion().equals(dataVersion)
                    || !provenance.topologyVersion().equals(topologyVersion)
                    || !provenance.normalizationPolicyVersion().equals(normalizationPolicyVersion)
                    || !provenance.matchesContext(topology, reportingZone, policy)) {
                throw new IllegalArgumentException("normalization partition has incompatible version, zone or R7 policy");
            }
            if (!result.month().equals(month) || result.month().isBefore(firstMonth)
                    || result.month().isAfter(lastMonth)) {
                throw new IllegalArgumentException("normalization partition has an incompatible period");
            }
            PartitionKey key = new PartitionKey(result.deviceId(), result.meterKind());
            if (unique.putIfAbsent(key, result) != null) {
                throw new IllegalArgumentException("duplicate device-month normalization partition");
            }
            for (MonthlyEnergy energy : result.monthlyEnergies()) {
                TopologyAssociation association = topologyIndex.association(energy.topologyAssociationId())
                        .orElseThrow(() -> new IllegalArgumentException("normalized row has unknown topology association"));
                if (!association.meterId().equals(energy.deviceId())
                        || association.meterKind() != energy.meterKind()
                        || !association.transformerId().equals(energy.transformerId())
                        || !association.intersects(monthStart, monthEnd)) {
                    throw new IllegalArgumentException("normalized row conflicts with this context's topology and period");
                }
            }
        }
        return unique.values().stream().sorted(Comparator
                .comparing((NormalizationResult result) -> result.meterKind().name())
                .thenComparing(result -> result.deviceId().value())).toList();
    }

    private Map<TransformerId, List<MonthlyEnergy>> normalizedRowsByTransformer(
            List<NormalizationResult> partitions) {
        Map<TransformerId, List<MonthlyEnergy>> rows = new HashMap<>();
        for (NormalizationResult partition : partitions) {
            for (MonthlyEnergy energy : partition.monthlyEnergies()) {
                rows.computeIfAbsent(energy.transformerId(), ignored -> new ArrayList<>()).add(energy);
            }
        }
        rows.replaceAll((transformerId, energies) -> energies.stream()
                .sorted(Comparator.comparing(energy -> energy.topologyAssociationId().value())).toList());
        return rows;
    }

    private List<MonthlyEnergy> normalizedRowsForTransformer(List<NormalizationResult> partitions,
                                                              TransformerId transformerId) {
        List<MonthlyEnergy> rows = new ArrayList<>();
        for (NormalizationResult partition : partitions) {
            partition.monthlyEnergies().stream()
                    .filter(energy -> energy.transformerId().equals(transformerId))
                    .forEach(rows::add);
        }
        return rows.stream().sorted(Comparator.comparing(
                energy -> energy.topologyAssociationId().value())).toList();
    }

    private TransformerBalanceInput transformerInput(Transformer transformer, YearMonth month,
                                                     List<MonthlyEnergy> normalizedRows) {
        Instant start = month.atDay(1).atStartOfDay(reportingZone).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(reportingZone).toInstant();
        List<TopologyAssociation> active = topologyIndex.associationsForTransformerDuring(
                transformer.id(), start, end);
        List<MeterId> expectedMeters = topologyIndex.smartMeterIdsForTransformerDuring(
                transformer.id(), start, end);
        Map<AssociationId, MonthlyEnergy> energiesByAssociation = new HashMap<>();
        for (MonthlyEnergy energy : normalizedRows) {
            if (energy.transformerId().equals(transformer.id())) {
                energiesByAssociation.put(energy.topologyAssociationId(), energy);
            }
        }
        List<TopologyAssociation> macroAssociations = active.stream()
                .filter(association -> association.meterKind() == MeterKind.TRANSFORMER_MACRO_METER).toList();
        Optional<MonthlyEnergy> macro = macroAssociations.size() == 1
                ? Optional.ofNullable(energiesByAssociation.get(macroAssociations.getFirst().id()))
                : Optional.empty();
        List<MonthlyEnergy> smart = new ArrayList<>();
        for (MeterId meterId : expectedMeters) {
            active.stream().filter(association -> association.meterKind() == MeterKind.SMART_METER
                            && association.meterId().equals(meterId))
                    .map(TopologyAssociation::id).sorted(Comparator.comparing(AssociationId::value))
                    .map(energiesByAssociation::get).filter(Objects::nonNull).findFirst().ifPresent(smart::add);
        }
        return new TransformerBalanceInput(transformer.id(), transformer.circuitId(), month,
                expectedMeters, macro, smart);
    }

    private void requireMonth(YearMonth month) {
        Objects.requireNonNull(month, "month is required");
        if (month.isBefore(firstMonth) || month.isAfter(lastMonth)) {
            throw new IllegalArgumentException("month is outside this R7 processing context");
        }
    }

    private record PartitionKey(MeterId deviceId, MeterKind meterKind) { }
}
