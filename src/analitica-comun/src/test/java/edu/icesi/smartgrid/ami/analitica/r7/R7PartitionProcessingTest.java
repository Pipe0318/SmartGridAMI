package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class R7PartitionProcessingTest {
    private static final DataVersion DATA = new DataVersion("data-v1");
    private static final TopologyVersion TOPOLOGY_VERSION = new TopologyVersion("topology-v1");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-v1");
    private static final R7Policy POLICY = new R7Policy(new R7PolicyVersion("policy-v1"), BigDecimal.ONE,
            new BigDecimal("10"), 2, 6, RoundingMode.HALF_EVEN);
    private static final EnergyNormalizationPolicy SOURCE_POLICY = new EnergyNormalizationPolicy(
            NORMALIZATION, NormalizationStrategy.MONTHLY_AGGREGATE, EnergySourceUnit.KILOWATT_HOUR,
            Optional.empty(), Optional.empty());
    private static final YearMonth JAN = YearMonth.of(2025, 1);
    private static final MeterId MACRO = new MeterId("M-MACRO");
    private static final MeterId SMART = new MeterId("M-SMART");
    private static final TransformerId TRANSFORMER = new TransformerId("T-1");
    private static final CircuitId CIRCUIT = new CircuitId("C-1");
    private static final AssociationId MACRO_ASSOC = new AssociationId("A-MACRO");
    private static final AssociationId SMART_ASSOC = new AssociationId("A-SMART");
    private static final ZoneId UTC = ZoneId.of("UTC");

    @Test
    void monthPartitionsMatchIntegralBalancesAndClassificationIndependentOfInputOrder() {
        R7ProcessingContext context = context(JAN, JAN.plusMonths(1), DATA, TOPOLOGY_VERSION,
                NORMALIZATION, UTC, POLICY, topology(TOPOLOGY_VERSION));
        List<NormalizationResult> allPartitions = new ArrayList<>();
        List<TransformerMonthlyBalance> integralTransformers = new ArrayList<>();
        List<CircuitMonthlyBalance> integralCircuits = new ArrayList<>();
        for (YearMonth month : List.of(JAN, JAN.plusMonths(1))) {
            List<NormalizationResult> monthPartitions = normalizedMonth(context, month, "100", "80");
            allPartitions.addAll(monthPartitions);
            TransformerBalanceInput transformerInput = transformerInput(month, monthPartitions);
            TransformerMonthlyBalance integralTransformer = new TransformerMonthlyBalanceCalculator().calculate(
                    transformerInput, context.topologyIndex(), POLICY, UTC,
                    SmartMeterPopulationEvidence.NOT_APPLICABLE);
            CircuitMonthlyBalance integralCircuit = new CircuitMonthlyBalanceCalculator().calculate(
                    new CircuitBalanceInput(CIRCUIT, month, List.of(TRANSFORMER), List.of(transformerInput)),
                    context.topologyIndex(), POLICY, UTC);
            TransformerBalancePartition partitionedTransformer = context.balanceTransformer(
                    TRANSFORMER, month, monthPartitions);
            List<TransformerBalancePartition> transformerMonth = context.balanceTransformers(month, monthPartitions);
            CircuitBalancePartition partitionedCircuit = context.balanceCircuit(CIRCUIT, month, monthPartitions);
            List<CircuitBalancePartition> circuitMonth = context.balanceCircuits(month, monthPartitions);
            assertEquals(integralTransformer, partitionedTransformer.balance());
            assertEquals(List.of(integralTransformer), transformerMonth.stream()
                    .map(TransformerBalancePartition::balance).toList());
            assertEquals(integralCircuit, partitionedCircuit.balance());
            assertEquals(List.of(integralCircuit), circuitMonth.stream()
                    .map(CircuitBalancePartition::balance).toList());

            List<NormalizationResult> reversed = new ArrayList<>(monthPartitions);
            Collections.reverse(reversed);
            TransformerBalancePartition reorderedTransformer = context.balanceTransformer(
                    TRANSFORMER, month, reversed);
            CircuitBalancePartition reorderedCircuit = context.balanceCircuit(CIRCUIT, month, reversed);
            assertEquals(partitionedTransformer.balance(), reorderedTransformer.balance());
            assertEquals(partitionedCircuit.balance(), reorderedCircuit.balance());
            integralTransformers.add(integralTransformer);
            integralCircuits.add(integralCircuit);
        }

        R7Request integralRequest = R7Request.fromNormalizationResults(DATA, TOPOLOGY_VERSION,
                NORMALIZATION, JAN, JAN.plusMonths(1), UTC, context.topology(), allPartitions, POLICY);
        R7Result integralClassified = new EnergyClassificationService().classify(
                new R7Result(DATA, TOPOLOGY_VERSION, NORMALIZATION, POLICY.policyVersion(), UTC,
                        JAN, JAN.plusMonths(1), integralTransformers, integralCircuits), integralRequest);

        R7StreamingClassifier streaming = new R7StreamingClassifier();
        R7ClassificationCursor transformerCursor = streaming.startTransformer(context, TRANSFORMER);
        R7ClassificationCursor circuitCursor = streaming.startCircuit(context, CIRCUIT);
        List<TransformerMonthlyBalance> streamedTransformers = new ArrayList<>();
        List<CircuitMonthlyBalance> streamedCircuits = new ArrayList<>();
        for (YearMonth month : List.of(JAN, JAN.plusMonths(1))) {
            List<NormalizationResult> monthPartitions = allPartitions.stream()
                    .filter(result -> result.month().equals(month)).toList();
            R7ClassifiedPartition<TransformerMonthlyBalance> transformerStep = streaming.classify(
                    context.balanceTransformer(TRANSFORMER, month, monthPartitions), transformerCursor);
            R7ClassifiedPartition<CircuitMonthlyBalance> circuitStep = streaming.classify(
                    context.balanceCircuit(CIRCUIT, month, monthPartitions), circuitCursor);
            streamedTransformers.add(transformerStep.balance());
            streamedCircuits.add(circuitStep.balance());
            transformerCursor = transformerStep.nextCursor();
            circuitCursor = circuitStep.nextCursor();
        }
        assertTrue(transformerCursor.isComplete());
        assertTrue(circuitCursor.isComplete());
        assertEquals(integralClassified.transformerBalances(), streamedTransformers);
        assertEquals(integralClassified.circuitBalances(), streamedCircuits);
        assertEquals(EnergyClassification.WATCH, streamedTransformers.get(0).classification());
        assertEquals(EnergyClassification.CRITICAL, streamedTransformers.get(1).classification());
        assertEquals(EnergyClassification.CRITICAL, streamedCircuits.get(1).classification());
        assertFalse(List.of(R7ProcessingContext.class.getDeclaredFields()).stream()
                .anyMatch(field -> field.getName().toLowerCase().contains("energies")
                        || field.getName().toLowerCase().contains("balances")));
    }

    @Test
    void explicitMissingMonthBreaksStreakAndSkippedMonthIsRejected() {
        R7ProcessingContext context = context(JAN, JAN.plusMonths(3), DATA, TOPOLOGY_VERSION,
                NORMALIZATION, UTC, POLICY, topology(TOPOLOGY_VERSION));
        R7StreamingClassifier classifier = new R7StreamingClassifier();
        R7ClassificationCursor cursor = classifier.startTransformer(context, TRANSFORMER);
        R7ClassifiedPartition<TransformerMonthlyBalance> jan = classifier.classify(
                context.balanceTransformer(TRANSFORMER, JAN, normalizedMonth(context, JAN, "100", "80")), cursor);
        cursor = jan.nextCursor();

        YearMonth march = JAN.plusMonths(2);
        TransformerBalancePartition marchBalance = context.balanceTransformer(
                TRANSFORMER, march, normalizedMonth(context, march, "100", "80"));
        R7ClassificationCursor expectedFebruary = cursor;
        assertThrows(IllegalArgumentException.class, () -> classifier.classify(marchBalance, expectedFebruary));

        R7ClassifiedPartition<TransformerMonthlyBalance> feb = classifier.classify(
                context.missingTransformer(TRANSFORMER, JAN.plusMonths(1)), cursor);
        assertEquals(EnergyClassification.NOT_EVALUABLE, feb.balance().classification());
        R7ClassifiedPartition<TransformerMonthlyBalance> mar = classifier.classify(marchBalance, feb.nextCursor());
        R7ClassifiedPartition<TransformerMonthlyBalance> apr = classifier.classify(
                context.balanceTransformer(TRANSFORMER, JAN.plusMonths(3),
                        normalizedMonth(context, JAN.plusMonths(3), "100", "80")), mar.nextCursor());
        assertEquals(EnergyClassification.WATCH, jan.balance().classification());
        assertEquals(EnergyClassification.WATCH, mar.balance().classification());
        assertEquals(EnergyClassification.CRITICAL, apr.balance().classification());
        assertTrue(apr.nextCursor().isComplete());
    }

    @Test
    void processingRejectsMissingProvenanceAndEveryIncompatibleEnvelopeField() {
        TopologySnapshot snapshot = topology(TOPOLOGY_VERSION);
        R7ProcessingContext base = context(JAN, JAN, DATA, TOPOLOGY_VERSION,
                NORMALIZATION, UTC, POLICY, snapshot);
        NormalizationResult authentic = normalizedMonth(base, JAN, "100", "80").getFirst();
        assertEquals(1, base.validatePartitions(List.of(authentic), JAN).size());
        assertThrows(IllegalArgumentException.class,
                () -> base.validatePartitions(List.of(authentic, authentic), JAN),
                "the same device-month partition cannot be accounted twice");

        TransformerBalancePartition missingPopulation = base.balanceTransformer(
                TRANSFORMER, JAN, List.of(authentic));
        assertEquals(BalanceQualityStatus.INCOMPLETE, missingPopulation.balance().qualityStatus());
        assertTrue(missingPopulation.balance().qualityFlags()
                .contains(QualityFlag.MISSING_EXPECTED_SMART_METER));
        assertEquals(EnergyClassification.NOT_EVALUABLE, missingPopulation.balance().classification());

        NormalizationResult untrusted = new NormalizationResult(authentic.dataVersion(), authentic.topologyVersion(),
                authentic.normalizationPolicyVersion(), authentic.deviceId(), authentic.meterKind(), authentic.month(),
                authentic.monthlyEnergies(), authentic.rejectedObservations(), authentic.partitionRejections(),
                authentic.acceptedCount(), authentic.duplicateCount());
        assertThrows(IllegalArgumentException.class, () -> base.validatePartitions(List.of(untrusted), JAN));

        assertRejects(base, context(JAN, JAN, new DataVersion("data-v2"), TOPOLOGY_VERSION,
                NORMALIZATION, UTC, POLICY, snapshot), authentic, JAN);
        assertRejects(base, context(JAN, JAN, DATA, TOPOLOGY_VERSION,
                new NormalizationPolicyVersion("normalization-v2"), UTC, POLICY, snapshot), authentic, JAN);
        assertRejects(base, context(JAN, JAN, DATA, TOPOLOGY_VERSION,
                NORMALIZATION, ZoneId.of("America/Bogota"), POLICY, snapshot), authentic, JAN);
        R7Policy differentPolicy = new R7Policy(new R7PolicyVersion("policy-v2"), BigDecimal.ONE,
                new BigDecimal("10"), 2, 6, RoundingMode.HALF_EVEN);
        assertRejects(base, context(JAN, JAN, DATA, TOPOLOGY_VERSION,
                NORMALIZATION, UTC, differentPolicy, snapshot), authentic, JAN);

        TopologyVersion otherTopologyVersion = new TopologyVersion("topology-v2");
        R7ProcessingContext otherTopology = context(JAN, JAN, DATA, otherTopologyVersion,
                NORMALIZATION, UTC, POLICY, topology(otherTopologyVersion));
        assertRejects(base, otherTopology, authentic, JAN);
        TopologySnapshot sameLabelDifferentObject = topology(TOPOLOGY_VERSION);
        R7ProcessingContext copiedTopologyContext = context(JAN, JAN, DATA, TOPOLOGY_VERSION,
                NORMALIZATION, UTC, POLICY, sameLabelDifferentObject);
        assertRejects(base, copiedTopologyContext, authentic, JAN);
        assertThrows(IllegalArgumentException.class, () -> base.validatePartitions(List.of(authentic), JAN.plusMonths(1)));
    }

    @Test
    void independentConcurrentPartitionsShareOnlyImmutableContextAndIndex() throws Exception {
        R7ProcessingContext context = context(JAN, JAN, DATA, TOPOLOGY_VERSION,
                NORMALIZATION, UTC, POLICY, topology(TOPOLOGY_VERSION));
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Future<TransformerMonthlyBalance>> results = new ArrayList<>();
            for (int index = 0; index < 24; index++) {
                results.add(executor.submit(() -> context.balanceTransformer(TRANSFORMER, JAN,
                                normalizedMonth(context, JAN, "100", "80"))
                        .balance()));
            }
            TransformerMonthlyBalance expected = results.getFirst().get(5, TimeUnit.SECONDS);
            for (Future<TransformerMonthlyBalance> result : results) {
                assertEquals(expected, result.get(5, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static void assertRejects(R7ProcessingContext actual, R7ProcessingContext supplied,
                                      NormalizationResult result, YearMonth month) {
        assertThrows(IllegalArgumentException.class,
                () -> supplied.validatePartitions(List.of(result), month));
    }

    private static List<NormalizationResult> normalizedMonth(R7ProcessingContext context,
                                                              YearMonth month,
                                                              String macroKwh, String smartKwh) {
        NormalizationResult macro = context.normalize(MACRO, MeterKind.TRANSFORMER_MACRO_METER,
                month, SOURCE_POLICY, List.of(new MonthlyAggregate(MACRO, month, new BigDecimal(macroKwh),
                        EnergySourceUnit.KILOWATT_HOUR, "macro-" + month, true)));
        NormalizationResult smart = context.normalize(SMART, MeterKind.SMART_METER,
                month, SOURCE_POLICY, List.of(new MonthlyAggregate(SMART, month, new BigDecimal(smartKwh),
                        EnergySourceUnit.KILOWATT_HOUR, "smart-" + month, true)));
        return List.of(macro, smart);
    }

    private static TransformerBalanceInput transformerInput(YearMonth month,
                                                              List<NormalizationResult> partitions) {
        List<MonthlyEnergy> energies = partitions.stream().flatMap(result -> result.monthlyEnergies().stream()).toList();
        MonthlyEnergy macro = energies.stream().filter(energy -> energy.meterKind() == MeterKind.TRANSFORMER_MACRO_METER)
                .findFirst().orElseThrow();
        List<MonthlyEnergy> smart = energies.stream().filter(energy -> energy.meterKind() == MeterKind.SMART_METER).toList();
        return new TransformerBalanceInput(TRANSFORMER, CIRCUIT, month, List.of(SMART),
                Optional.of(macro), smart);
    }

    private static R7ProcessingContext context(YearMonth first, YearMonth last, DataVersion dataVersion,
                                               TopologyVersion topologyVersion,
                                               NormalizationPolicyVersion normalizationVersion,
                                               ZoneId zone, R7Policy policy, TopologySnapshot topology) {
        return new R7ProcessingContext(dataVersion, topologyVersion, normalizationVersion,
                first, last, zone, topology, policy);
    }

    private static TopologySnapshot topology(TopologyVersion version) {
        return new TopologySnapshot(version, List.of(new Circuit(CIRCUIT)),
                List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(new MacroMeter(MACRO)),
                List.of(new SmartMeter(SMART, ConsumerProfile.RESIDENTIAL)), List.of(
                association(MACRO_ASSOC, MACRO, MeterKind.TRANSFORMER_MACRO_METER),
                association(SMART_ASSOC, SMART, MeterKind.SMART_METER)));
    }

    private static TopologyAssociation association(AssociationId id, MeterId meter, MeterKind kind) {
        return new TopologyAssociation(id, meter, kind, TRANSFORMER,
                Instant.parse("2020-01-01T00:00:00Z"), Optional.empty());
    }
}
