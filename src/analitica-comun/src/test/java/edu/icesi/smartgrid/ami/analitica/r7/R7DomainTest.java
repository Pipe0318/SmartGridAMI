package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class R7DomainTest {
    private static final CircuitId CIRCUIT = new CircuitId("C-01");
    private static final TransformerId TRANSFORMER = new TransformerId("T-101");
    private static final MeterId MACRO = new MeterId("M-01");
    private static final MeterId SMART = new MeterId("SM-01");
    private static final AssociationId MACRO_ASSOC = new AssociationId("A-M-01");
    private static final AssociationId SMART_ASSOC = new AssociationId("A-SM-01");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-1");
    private static final YearMonth MONTH = YearMonth.of(2025, 1);

    @Test
    void identifiersRejectBlankOrWhitespaceMutations() {
        assertThrows(IllegalArgumentException.class, () -> new MeterId("  "));
        assertThrows(IllegalArgumentException.class, () -> new TransformerId(" T-1"));
        assertThrows(NullPointerException.class, () -> new CircuitId(null));
        assertEquals("C-01", CIRCUIT.value());
    }

    @Test
    void topologyCopiesCollectionsAndPreservesTheElectricalHierarchy() {
        ArrayList<Circuit> circuits = new ArrayList<>(List.of(new Circuit(CIRCUIT)));
        ArrayList<Transformer> transformers = new ArrayList<>(List.of(new Transformer(TRANSFORMER, CIRCUIT)));
        TopologySnapshot topology = topology(circuits, transformers);
        circuits.clear();
        transformers.clear();

        assertEquals(1, topology.circuits().size());
        assertEquals(CIRCUIT, topology.transformers().getFirst().circuitId());
        assertThrows(UnsupportedOperationException.class, () -> topology.circuits().add(new Circuit(CIRCUIT)));
    }

    @Test
    void topologyRejectsOrphanTransformersMetersAndOverlappingAssociations() {
        assertThrows(IllegalArgumentException.class, () -> new TopologySnapshot(
                new TopologyVersion("topology-1"), List.of(),
                List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(), List.of(), List.of()));

        TopologyAssociation a = association(SMART_ASSOC, SMART, MeterKind.SMART_METER, TRANSFORMER,
                Instant.parse("2025-01-01T00:00:00Z"), Optional.of(Instant.parse("2025-02-01T00:00:00Z")));
        TopologyAssociation b = association(new AssociationId("A-SM-02"), SMART, MeterKind.SMART_METER, TRANSFORMER,
                Instant.parse("2025-01-15T00:00:00Z"), Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> new TopologySnapshot(
                new TopologyVersion("topology-1"), List.of(new Circuit(CIRCUIT)),
                List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(),
                List.of(SmartMeter.withUnknownProfile(SMART)), List.of(a, b)));
    }

    @Test
    void halfOpenAssociationWindowsAllowAdjacentAssignments() {
        TopologyAssociation january = association(SMART_ASSOC, SMART, MeterKind.SMART_METER, TRANSFORMER,
                Instant.parse("2025-01-01T00:00:00Z"), Optional.of(Instant.parse("2025-02-01T00:00:00Z")));
        TopologyAssociation february = association(new AssociationId("A-SM-02"), SMART, MeterKind.SMART_METER, TRANSFORMER,
                Instant.parse("2025-02-01T00:00:00Z"), Optional.empty());
        assertFalse(january.overlaps(february));
        assertTrue(january.intersects(Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2025-02-01T00:00:00Z")));
        assertFalse(january.intersects(Instant.parse("2025-02-01T00:00:00Z"), Instant.parse("2025-03-01T00:00:00Z")));
    }

    @Test
    void monthlyEnergyDistinguishesKnownZeroFromMissingAndInvalid() {
        MonthlyEnergy measuredZero = energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                BigDecimal.ZERO, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        MonthlyEnergy missing = energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                null, null, EnergyQualityStatus.INCOMPLETE, Set.of(QualityFlag.MISSING_EXPECTED_SMART_METER));
        MonthlyEnergy negative = energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                new BigDecimal("-1"), BigDecimal.ONE, EnergyQualityStatus.INVALID,
                Set.of(QualityFlag.NEGATIVE_INPUT_ENERGY));

        assertEquals(0, measuredZero.knownEnergyKwh().orElseThrow().compareTo(BigDecimal.ZERO));
        assertTrue(missing.knownEnergyKwh().isEmpty());
        assertEquals(new BigDecimal("-1"), negative.knownEnergyKwh().orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                new BigDecimal("-1"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                BigDecimal.ONE, new BigDecimal("1.01"), EnergyQualityStatus.VALID, Set.of()));
    }

    @Test
    void energyQualityFlagsAreDefensivelyCopied() {
        var flags = new java.util.HashSet<QualityFlag>();
        flags.add(QualityFlag.INPUT_REORDERED);
        MonthlyEnergy row = energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                BigDecimal.ZERO, BigDecimal.ONE, EnergyQualityStatus.VALID, flags);
        flags.clear();
        assertTrue(row.qualityFlags().contains(QualityFlag.INPUT_REORDERED));
        assertThrows(UnsupportedOperationException.class, () -> row.qualityFlags().clear());
    }

    @Test
    void policyRequiresExplicitValidParametersAndDoesNotRoundInputs() {
        BigDecimal threshold = new BigDecimal("33.3333333");
        R7Policy policy = policy(threshold);
        assertSame(threshold, policy.lossThresholdPct());
        assertEquals(RoundingMode.HALF_EVEN, policy.roundingMode());
        assertThrows(IllegalArgumentException.class, () -> new R7Policy(new R7PolicyVersion("p"),
                BigDecimal.ZERO, BigDecimal.ONE, 1, 6, RoundingMode.HALF_EVEN));
        assertThrows(IllegalArgumentException.class, () -> new R7Policy(new R7PolicyVersion("p"),
                BigDecimal.ONE, BigDecimal.ONE, 0, 6, RoundingMode.HALF_EVEN));
    }

    @Test
    void transformerInputKeepsExpectedMissingAndObservedCountsSeparate() {
        MonthlyEnergy row = energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                BigDecimal.ZERO, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TransformerBalanceInput input = new TransformerBalanceInput(TRANSFORMER, CIRCUIT, MONTH,
                List.of(SMART, new MeterId("SM-02")), Optional.empty(), List.of(row));
        assertEquals(2, input.expectedSmartMeterCount());
        assertEquals(1, input.observedSmartMeterCount());
        assertTrue(input.macroEnergy().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new TransformerBalanceInput(TRANSFORMER, CIRCUIT, MONTH,
                List.of(SMART), Optional.empty(), List.of(row, row)));
    }

    @Test
    void circuitInputRejectsDuplicateOrForeignTransformerRows() {
        TransformerBalanceInput input = new TransformerBalanceInput(TRANSFORMER, CIRCUIT, MONTH,
                List.of(), Optional.empty(), List.of());
        CircuitBalanceInput valid = new CircuitBalanceInput(CIRCUIT, MONTH, List.of(TRANSFORMER), List.of(input));
        assertEquals(1, valid.observedTransformerCount());
        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(CIRCUIT, MONTH,
                List.of(TRANSFORMER), List.of(input, input)));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(CIRCUIT, MONTH,
                List.of(new TransformerId("T-OTHER")), List.of(input)));
    }

    @Test
    void requestValidatesVersionsTopologyAndPeriodAndFreezesRows() {
        TopologySnapshot topology = topology();
        MonthlyEnergy macroEnergy = energy(MeterKind.TRANSFORMER_MACRO_METER, MACRO, MACRO_ASSOC,
                new BigDecimal("1000"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        MonthlyEnergy smartEnergy = energy(MeterKind.SMART_METER, SMART, SMART_ASSOC,
                new BigDecimal("800"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        ArrayList<MonthlyEnergy> source = new ArrayList<>(List.of(smartEnergy, macroEnergy));
        R7Request request = request(topology, source);
        source.clear();

        assertEquals(2, request.monthlyEnergies().size());
        assertEquals(MACRO, request.monthlyEnergies().getFirst().deviceId());
        assertThrows(UnsupportedOperationException.class, () -> request.monthlyEnergies().clear());
        assertThrows(IllegalArgumentException.class, () -> new R7Request(new DataVersion("data-1"),
                new TopologyVersion("wrong"), NORMALIZATION, MONTH, MONTH, ZoneId.of("UTC"),
                topology, List.of(), policy(BigDecimal.TEN)));
        assertThrows(IllegalArgumentException.class, () -> new R7Request(new DataVersion("data-1"),
                topology.topologyVersion(), NORMALIZATION, MONTH.plusMonths(1), MONTH, ZoneId.of("UTC"),
                topology, List.of(), policy(BigDecimal.TEN)));
    }

    @Test
    void requestRejectsEnergyWhoseAssociationDoesNotMatchItsMeter() {
        TopologySnapshot topology = topology();
        MonthlyEnergy forged = energy(MeterKind.SMART_METER, new MeterId("SM-OTHER"), SMART_ASSOC,
                BigDecimal.ONE, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        assertThrows(IllegalArgumentException.class, () -> request(topology, List.of(forged)));
    }

    @Test
    void recommendedRequestPathMustRejectPartitionsFromDifferentDataVersions() {
        TopologySnapshot topology = topology();
        DataVersion otherData = new DataVersion("data-2");
        NormalizationResult macroPartition = normalizedAggregate(topology, new DataVersion("data-1"),
                MACRO, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION, MONTH, "macro-row");
        NormalizationResult smartPartition = normalizedAggregate(topology, otherData,
                SMART, MeterKind.SMART_METER, NORMALIZATION, MONTH, "smart-row");
        List<MonthlyEnergy> mixedRows = new ArrayList<>(macroPartition.monthlyEnergies());
        mixedRows.addAll(smartPartition.monthlyEnergies());

        R7Request legacyRequest = new R7Request(new DataVersion("data-1"), topology.topologyVersion(),
                NORMALIZATION, MONTH, MONTH, ZoneId.of("UTC"), topology, mixedRows, policy(BigDecimal.TEN));
        assertEquals(2, legacyRequest.monthlyEnergies().size(),
                "the old raw-row API has no source provenance and currently accepts the mixed partitions");
        assertFalse(legacyRequest.hasVerifiedNormalizationProvenance());

        assertThrows(IllegalArgumentException.class, () -> versionedRequest(topology,
                List.of(macroPartition, smartPartition)));
    }

    @Test
    void versionedRequestAcceptsMatchingPartitionsAndRejectsMissingOrChangedProvenance() {
        TopologySnapshot topology = topology();
        NormalizationResult macro = normalizedAggregate(topology, new DataVersion("data-1"),
                MACRO, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION, MONTH, "macro-row");
        NormalizationResult smart = normalizedAggregate(topology, new DataVersion("data-1"),
                SMART, MeterKind.SMART_METER, NORMALIZATION, MONTH, "smart-row");

        R7Request verified = versionedRequest(topology, List.of(macro, smart));
        assertTrue(verified.hasVerifiedNormalizationProvenance());
        assertEquals(2, verified.monthlyEnergies().size());
        assertEquals(2, verified.normalizationProvenance().size());

        NormalizationResult unprovenanced = new NormalizationResult(macro.dataVersion(), macro.topologyVersion(),
                macro.normalizationPolicyVersion(), macro.deviceId(), macro.meterKind(), macro.month(),
                macro.monthlyEnergies(), macro.rejectedObservations(), macro.partitionRejections(),
                macro.acceptedCount(), macro.duplicateCount());
        assertFalse(unprovenanced.hasVerifiedProvenance());
        assertThrows(IllegalArgumentException.class, () -> versionedRequest(topology,
                List.of(unprovenanced, smart)));
        assertThrows(IllegalArgumentException.class, () -> R7Request.fromNormalizationResults(
                new DataVersion("data-1"), topology.topologyVersion(), NORMALIZATION, MONTH, MONTH,
                ZoneId.of("UTC"), topology, List.of(), policy(BigDecimal.TEN)));

        assertThrows(IllegalArgumentException.class, () -> new NormalizationResult(new DataVersion("data-2"),
                macro.topologyVersion(), macro.normalizationPolicyVersion(), macro.deviceId(), macro.meterKind(),
                macro.month(), macro.monthlyEnergies(), macro.rejectedObservations(), macro.partitionRejections(),
                macro.acceptedCount(), macro.duplicateCount(), macro.provenance()));
        assertThrows(IllegalArgumentException.class, () -> new R7Request(new DataVersion("data-1"),
                topology.topologyVersion(), NORMALIZATION, MONTH, MONTH, ZoneId.of("UTC"), topology,
                macro.monthlyEnergies(), policy(BigDecimal.TEN), List.of(smart.provenance())));
    }

    @Test
    void versionedRequestRejectsIncompatibleTopologyNormalizationPolicyAndPeriod() {
        TopologySnapshot topology = topology();
        TopologySnapshot otherTopology = new TopologySnapshot(new TopologyVersion("topology-2"),
                topology.circuits(), topology.transformers(), topology.macroMeters(),
                topology.smartMeters(), topology.associations());
        NormalizationResult wrongTopology = normalizedAggregate(otherTopology, new DataVersion("data-1"),
                MACRO, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION, MONTH, "wrong-topology");
        NormalizationResult wrongNormalization = normalizedAggregate(topology, new DataVersion("data-1"),
                MACRO, MeterKind.TRANSFORMER_MACRO_METER, new NormalizationPolicyVersion("normalization-2"),
                MONTH, "wrong-normalization");
        NormalizationResult wrongPeriod = normalizedAggregate(topology, new DataVersion("data-1"),
                MACRO, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION, MONTH.plusMonths(1), "wrong-period");

        assertThrows(IllegalArgumentException.class, () -> versionedRequest(topology, List.of(wrongTopology)));
        assertThrows(IllegalArgumentException.class, () -> versionedRequest(topology, List.of(wrongNormalization)));
        assertThrows(IllegalArgumentException.class, () -> versionedRequest(topology, List.of(wrongPeriod)));
    }

    @Test
    void balanceModelsEnforceQualityStateAndDoNotChangeDecimalScale() {
        BigDecimal macro = new BigDecimal("1000.000");
        TransformerMonthlyBalance balance = new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                macro, new BigDecimal("800.000"), new BigDecimal("200.000"), new BigDecimal("20.000000"),
                1, 1, BigDecimal.ONE, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL);
        assertEquals(3, balance.macroKwh().scale());
        assertThrows(IllegalArgumentException.class, () -> new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                macro, new BigDecimal("800"), new BigDecimal("199"), new BigDecimal("20"),
                1, 1, BigDecimal.ONE, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL));
    }

    @Test
    void zeroMacroWithPositiveConsumptionRequiresReviewAndNullPercentage() {
        assertThrows(IllegalArgumentException.class, () -> new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                BigDecimal.ZERO, new BigDecimal("5"), new BigDecimal("-5"), null,
                1, 1, BigDecimal.ONE, BalanceQualityStatus.ZERO_MACRO,
                Set.of(QualityFlag.ZERO_MACRO_INPUT), EnergyClassification.NOT_EVALUABLE));

        assertThrows(IllegalArgumentException.class, () -> new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                BigDecimal.ZERO, new BigDecimal("5"), new BigDecimal("-5"), null,
                1, 1, BigDecimal.ONE, BalanceQualityStatus.ZERO_MACRO,
                Set.of(QualityFlag.ZERO_MACRO_INPUT, QualityFlag.REVIEW_REQUIRED), EnergyClassification.NOT_EVALUABLE));

        TransformerMonthlyBalance reviewed = new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                BigDecimal.ZERO, new BigDecimal("5"), new BigDecimal("-5"), null,
                1, 1, BigDecimal.ONE, BalanceQualityStatus.ZERO_MACRO,
                Set.of(QualityFlag.ZERO_MACRO_INPUT, QualityFlag.NEGATIVE_RESIDUAL,
                        QualityFlag.REVIEW_REQUIRED), EnergyClassification.NOT_EVALUABLE);
        assertNull(reviewed.lossPct());
        assertEquals(new BigDecimal("-5"), reviewed.lossKwh());

        CircuitMonthlyBalance reviewedCircuit = new CircuitMonthlyBalance(CIRCUIT, MONTH,
                BigDecimal.ZERO, new BigDecimal("5"), new BigDecimal("-5"), null,
                1, 1, BigDecimal.ONE, BalanceQualityStatus.ZERO_MACRO,
                Set.of(QualityFlag.ZERO_MACRO_INPUT, QualityFlag.NEGATIVE_RESIDUAL,
                        QualityFlag.REVIEW_REQUIRED), EnergyClassification.NOT_EVALUABLE);
        assertNull(reviewedCircuit.lossPct());
        assertEquals(new BigDecimal("-5"), reviewedCircuit.lossKwh());
    }

    @Test
    void negativeResidualCannotBeRepresentedAsValidNormalByPublicBalanceConstructors() {
        assertThrows(IllegalArgumentException.class, () -> new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                new BigDecimal("100"), new BigDecimal("120"), new BigDecimal("-20"), new BigDecimal("-20"),
                1, 1, BigDecimal.ONE, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL));
        assertThrows(IllegalArgumentException.class, () -> new CircuitMonthlyBalance(CIRCUIT, MONTH,
                new BigDecimal("100"), new BigDecimal("120"), new BigDecimal("-20"), new BigDecimal("-20"),
                1, 1, BigDecimal.ONE, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL));

        Set<QualityFlag> reviewedFlags = Set.of(QualityFlag.NEGATIVE_RESIDUAL, QualityFlag.REVIEW_REQUIRED);
        TransformerMonthlyBalance transformer = new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                new BigDecimal("100"), new BigDecimal("120"), new BigDecimal("-20"), new BigDecimal("-20"),
                1, 1, BigDecimal.ONE, BalanceQualityStatus.REVIEW_REQUIRED, reviewedFlags,
                EnergyClassification.NOT_EVALUABLE);
        CircuitMonthlyBalance circuit = new CircuitMonthlyBalance(CIRCUIT, MONTH,
                new BigDecimal("100"), new BigDecimal("120"), new BigDecimal("-20"), new BigDecimal("-20"),
                1, 1, BigDecimal.ONE, BalanceQualityStatus.REVIEW_REQUIRED, reviewedFlags,
                EnergyClassification.NOT_EVALUABLE);
        assertEquals(new BigDecimal("-20"), transformer.lossKwh());
        assertEquals(new BigDecimal("-20"), transformer.lossPct());
        assertEquals(reviewedFlags, transformer.qualityFlags());
        assertEquals(EnergyClassification.NOT_EVALUABLE, transformer.classification());
        assertEquals(new BigDecimal("-20"), circuit.lossKwh());
        assertEquals(new BigDecimal("-20"), circuit.lossPct());
        assertEquals(reviewedFlags, circuit.qualityFlags());
        assertEquals(EnergyClassification.NOT_EVALUABLE, circuit.classification());
    }

    @Test
    void confirmedEmptyPopulationCanOnlyProduceAnUnevaluableDiagnostic() {
        TransformerMonthlyBalance diagnostic = new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                new BigDecimal("1000"), BigDecimal.ZERO, new BigDecimal("1000"), new BigDecimal("100"),
                0, 0, null, BalanceQualityStatus.EMPTY_POPULATION,
                Set.of(QualityFlag.NO_ASSOCIATED_SMART_METERS), EnergyClassification.NOT_EVALUABLE);
        assertEquals(BalanceQualityStatus.EMPTY_POPULATION, diagnostic.qualityStatus());
        assertThrows(IllegalArgumentException.class, () -> new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, MONTH,
                new BigDecimal("1000"), BigDecimal.ZERO, new BigDecimal("1000"), new BigDecimal("100"),
                0, 0, null, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL));
    }

    @Test
    void resultOrdersBalancesAndRejectsRowsOutsideRequestedMonths() {
        TransformerMonthlyBalance january = validTransformer(new TransformerId("T-02"), YearMonth.of(2025, 1));
        TransformerMonthlyBalance february = validTransformer(new TransformerId("T-01"), YearMonth.of(2025, 2));
        R7Result result = new R7Result(new DataVersion("data-1"), new TopologyVersion("topology-1"),
                NORMALIZATION, new R7PolicyVersion("policy-1"), ZoneId.of("UTC"),
                MONTH, MONTH.plusMonths(1), List.of(january, february), List.of());
        assertEquals("T-01", result.transformerBalances().getFirst().transformerId().value());
        assertThrows(IllegalArgumentException.class, () -> new R7Result(new DataVersion("data-1"),
                new TopologyVersion("topology-1"), NORMALIZATION, new R7PolicyVersion("policy-1"),
                ZoneId.of("UTC"), MONTH, MONTH, List.of(february), List.of()));
    }

    private static TransformerMonthlyBalance validTransformer(TransformerId id, YearMonth month) {
        return new TransformerMonthlyBalance(id, CIRCUIT, month, new BigDecimal("10"), new BigDecimal("8"),
                new BigDecimal("2"), new BigDecimal("20"), 1, 1, BigDecimal.ONE,
                BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL);
    }

    private static R7Request request(TopologySnapshot topology, List<MonthlyEnergy> rows) {
        return new R7Request(new DataVersion("data-1"), topology.topologyVersion(), NORMALIZATION,
                MONTH, MONTH, ZoneId.of("UTC"), topology, rows, policy(BigDecimal.TEN));
    }

    private static R7Policy policy(BigDecimal threshold) {
        return new R7Policy(new R7PolicyVersion("r7-policy-test-1"), new BigDecimal("1.0"),
                threshold, 3, 6, RoundingMode.HALF_EVEN);
    }

    private static MonthlyEnergy energy(MeterKind kind, MeterId meterId, AssociationId associationId,
                                        BigDecimal kwh, BigDecimal coverage, EnergyQualityStatus status,
                                        Set<QualityFlag> flags) {
        return new MonthlyEnergy(meterId, kind, NORMALIZATION, associationId, TRANSFORMER, MONTH,
                kwh, coverage, status, flags);
    }

    private static NormalizationResult normalizedAggregate(TopologySnapshot topology, DataVersion dataVersion,
                                                            MeterId meter, MeterKind kind,
                                                            NormalizationPolicyVersion normalizationVersion,
                                                            YearMonth month, String sourceRecordId) {
        EnergyNormalizationPolicy sourcePolicy = new EnergyNormalizationPolicy(normalizationVersion,
                NormalizationStrategy.MONTHLY_AGGREGATE, EnergySourceUnit.KILOWATT_HOUR,
                Optional.empty(), Optional.empty());
        MonthlyAggregate aggregate = new MonthlyAggregate(meter, month, new BigDecimal("100"),
                EnergySourceUnit.KILOWATT_HOUR, sourceRecordId, true);
        NormalizationRequest request = new NormalizationRequest(dataVersion, meter, kind, month,
                ZoneId.of("UTC"), topology, policy(BigDecimal.TEN), sourcePolicy, List.of(aggregate));
        return new MonthlyEnergyNormalizer().normalize(request);
    }

    private static R7Request versionedRequest(TopologySnapshot topology,
                                              List<NormalizationResult> partitions) {
        return R7Request.fromNormalizationResults(new DataVersion("data-1"), topology.topologyVersion(),
                NORMALIZATION, MONTH, MONTH, ZoneId.of("UTC"), topology, partitions,
                policy(BigDecimal.TEN));
    }

    private static TopologySnapshot topology() {
        return topology(List.of(new Circuit(CIRCUIT)), List.of(new Transformer(TRANSFORMER, CIRCUIT)));
    }

    private static TopologySnapshot topology(List<Circuit> circuits, List<Transformer> transformers) {
        return new TopologySnapshot(new TopologyVersion("topology-1"), circuits, transformers,
                List.of(new MacroMeter(MACRO)), List.of(new SmartMeter(SMART, ConsumerProfile.RESIDENTIAL)),
                List.of(
                        association(MACRO_ASSOC, MACRO, MeterKind.TRANSFORMER_MACRO_METER, TRANSFORMER,
                                Instant.parse("2020-01-01T00:00:00Z"), Optional.empty()),
                        association(SMART_ASSOC, SMART, MeterKind.SMART_METER, TRANSFORMER,
                                Instant.parse("2020-01-01T00:00:00Z"), Optional.empty())));
    }

    private static TopologyAssociation association(AssociationId id, MeterId meterId, MeterKind kind,
                                                   TransformerId transformerId, Instant from, Optional<Instant> to) {
        return new TopologyAssociation(id, meterId, kind, transformerId, from, to);
    }
}
