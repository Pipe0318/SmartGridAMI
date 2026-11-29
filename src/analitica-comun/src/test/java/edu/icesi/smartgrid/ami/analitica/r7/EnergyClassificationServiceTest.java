package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class EnergyClassificationServiceTest {
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final DataVersion DATA = new DataVersion("classification-data-v1");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-v1");
    private static final TopologyVersion TOPOLOGY_VERSION = new TopologyVersion("topology-v1");
    private static final CircuitId CIRCUIT = new CircuitId("C-01");
    private static final TransformerId TRANSFORMER = new TransformerId("T-01");
    private static final EnergyClassificationService SERVICE = new EnergyClassificationService();

    @Test
    void at17MatchesIndependentSyntheticOracleForTransformersAndCircuits() throws IOException {
        Properties fixture = loadFixture();
        assertEquals("true", fixture.getProperty("synthetic"));
        R7Policy policy = policy(fixture.getProperty("policy.threshold_pct"),
                Integer.parseInt(fixture.getProperty("policy.consecutive_months")), "at17-policy");
        YearMonth first = YearMonth.parse(fixture.getProperty("range.first_month"));
        YearMonth last = YearMonth.parse(fixture.getProperty("range.last_month"));
        R7Request request = request(topology(TOPOLOGY_VERSION, List.of(CIRCUIT),
                List.of(new Transformer(TRANSFORMER, CIRCUIT))), first, last, policy);

        List<TransformerMonthlyBalance> transformerRows = new ArrayList<>();
        List<CircuitMonthlyBalance> circuitRows = new ArrayList<>();
        for (String monthText : fixture.getProperty("months").split(",")) {
            YearMonth month = YearMonth.parse(monthText);
            String macroText = fixture.getProperty(monthText + ".macro_kwh");
            if (macroText == null) {
                continue; // January 2026 is an intentional missing month in the oracle.
            }
            BigDecimal macro = new BigDecimal(macroText);
            BigDecimal loss = new BigDecimal(fixture.getProperty(monthText + ".loss_kwh"));
            transformerRows.add(transformerBalance(TRANSFORMER, CIRCUIT, month, macro, loss));
            circuitRows.add(circuitBalance(CIRCUIT, month, macro, loss));
        }

        R7Result actual = SERVICE.classify(result(request, transformerRows, circuitRows), request);
        List<EnergyClassification> expected = java.util.Arrays.stream(fixture.getProperty("expected").split(","))
                .map(EnergyClassification::valueOf).toList();

        assertEquals(expected, actual.transformerBalances().stream()
                .map(TransformerMonthlyBalance::classification).toList());
        assertEquals(expected, actual.circuitBalances().stream()
                .map(CircuitMonthlyBalance::classification).toList());
        assertEquals(first, actual.transformerBalances().getFirst().month());
        assertEquals(last, actual.transformerBalances().getLast().month());
        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.transformerBalances().get(3).qualityStatus());
        assertTrue(actual.transformerBalances().get(3).qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN));
    }

    @Test
    void exactStreakLengthAndLongerStreakBothBecomeCritical() {
        R7Policy policy = policy("15", 3, "streak-3");
        YearMonth first = YearMonth.of(2025, 10);
        R7Request request = request(singleEntityTopology(), first, YearMonth.of(2026, 1), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("15")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("16")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(3), bd("100"), bd("18")));

        List<EnergyClassification> actual = SERVICE.classify(result(request, rows, List.of()), request)
                .transformerBalances().stream().map(TransformerMonthlyBalance::classification).toList();

        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.WATCH,
                EnergyClassification.CRITICAL, EnergyClassification.CRITICAL), actual);
    }

    @Test
    void decemberAndJanuaryAreConsecutiveCalendarMonths() {
        YearMonth first = YearMonth.of(2025, 12);
        R7Policy policy = policy("15", 3, "year-boundary");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(2), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("15")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("16")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("17")));

        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.WATCH,
                        EnergyClassification.CRITICAL),
                SERVICE.classify(result(request, rows, List.of()), request).transformerBalances().stream()
                        .map(TransformerMonthlyBalance::classification).toList());
    }

    @Test
    void normalMonthBreaksStreakAndTheNextHighMonthStartsAtWatch() {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 3, "normal-break");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(4), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("16")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("14")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(3), bd("100"), bd("15")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(4), bd("100"), bd("19")));

        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.WATCH,
                        EnergyClassification.NORMAL, EnergyClassification.WATCH, EnergyClassification.WATCH),
                SERVICE.classify(result(request, rows, List.of()), request).transformerBalances().stream()
                        .map(TransformerMonthlyBalance::classification).toList());
    }

    @Test
    void missingMonthIsMaterializedAsUnknownAndBreaksStreak() {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 2, "gap-break");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(2), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("20")));

        List<TransformerMonthlyBalance> classified = SERVICE.classify(result(request, rows, List.of()), request)
                .transformerBalances();

        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.NOT_EVALUABLE,
                EnergyClassification.WATCH), classified.stream().map(TransformerMonthlyBalance::classification).toList());
        assertEquals(BalanceQualityStatus.INCOMPLETE, classified.get(1).qualityStatus());
        assertNull(classified.get(1).lossKwh());
        assertTrue(classified.get(1).qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN));
    }

    @Test
    void entityWithNoMonthlyRowsIsEmittedAsNonEvaluableAcrossTheRequestedRange() {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 2, "absent-series");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(1), policy);

        R7Result classified = SERVICE.classify(result(request, List.of(), List.of()), request);

        assertEquals(2, classified.transformerBalances().size());
        assertEquals(2, classified.circuitBalances().size());
        assertTrue(classified.transformerBalances().stream().allMatch(balance ->
                balance.qualityStatus() == BalanceQualityStatus.INCOMPLETE
                        && balance.classification() == EnergyClassification.NOT_EVALUABLE
                        && balance.qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN)));
        assertTrue(classified.circuitBalances().stream().allMatch(balance ->
                balance.qualityStatus() == BalanceQualityStatus.INCOMPLETE
                        && balance.classification() == EnergyClassification.NOT_EVALUABLE
                        && balance.qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN)));
    }

    @Test
    void incompleteInvalidZeroMacroAndNegativeResidualAreNotEvaluableAndResetStreak() {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 2, "quality-reset");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(5), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20")),
                incompleteTransformer(first.plusMonths(1)),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("20")),
                invalidTransformer(first.plusMonths(3)),
                zeroMacroTransformer(first.plusMonths(4)),
                negativeResidualTransformer(first.plusMonths(5)));

        List<TransformerMonthlyBalance> classified = SERVICE.classify(result(request, rows, List.of()), request)
                .transformerBalances();

        assertEquals(EnergyClassification.WATCH, classified.get(0).classification());
        assertEquals(EnergyClassification.NOT_EVALUABLE, classified.get(1).classification());
        assertEquals(EnergyClassification.WATCH, classified.get(2).classification());
        assertEquals(EnergyClassification.NOT_EVALUABLE, classified.get(3).classification());
        assertEquals(EnergyClassification.NOT_EVALUABLE, classified.get(4).classification());
        assertEquals(EnergyClassification.NOT_EVALUABLE, classified.get(5).classification());
        assertEquals(bd("-20"), classified.get(5).lossKwh());
        assertTrue(classified.get(5).qualityFlags().contains(QualityFlag.NEGATIVE_RESIDUAL));
    }

    @Test
    void thresholdUsesRawEnergiesInsteadOfRoundedDisplayPercentage() {
        YearMonth month = YearMonth.of(2025, 1);
        R7Policy policy = policy("33.3333333", 1, "fractional-threshold");
        R7Request request = request(singleEntityTopology(), month, month, policy);
        TransformerMonthlyBalance oneThird = transformerBalance(TRANSFORMER, CIRCUIT, month,
                bd("3"), bd("1"));
        assertEquals(bd("33.333333"), oneThird.lossPct());

        TransformerMonthlyBalance classified = SERVICE.classify(
                result(request, List.of(oneThird), List.of()), request).transformerBalances().getFirst();

        assertEquals(EnergyClassification.CRITICAL, classified.classification(),
                "exact 100*1 >= 33.3333333*3; the displayed 33.333333 is not the comparator");
        assertEquals(bd("3"), classified.macroKwh());
        assertEquals(bd("2"), classified.smartKwh());
        assertEquals(bd("1"), classified.lossKwh());
    }

    @Test
    void thresholdBelowEqualAndAboveCasesUseInclusiveComparison() {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 1, "inclusive-boundary");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(2), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("14.999")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("15")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("15.001")));

        assertEquals(List.of(EnergyClassification.NORMAL, EnergyClassification.CRITICAL,
                        EnergyClassification.CRITICAL),
                SERVICE.classify(result(request, rows, List.of()), request).transformerBalances().stream()
                        .map(TransformerMonthlyBalance::classification).toList());
    }

    @Test
    void minimumCoverageIsRequiredForTransformerAndCircuitClassificationAndResetsStreaks() {
        YearMonth first = YearMonth.of(2025, 1);
        BigDecimal minimumCoverage = bd("0.90");
        R7Policy policy = new R7Policy(new R7PolicyVersion("coverage-minimum"), minimumCoverage,
                bd("15"), 2, 6, RoundingMode.HALF_EVEN);
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(5), policy);

        List<TransformerMonthlyBalance> transformerRows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20"), bd("0.89")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("20"), minimumCoverage),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("20"), bd("0.91")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(3), bd("100"), bd("20"), bd("0.89")),
                incompleteTransformer(first.plusMonths(4)),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(5), bd("100"), bd("20"), bd("0.95")));
        List<CircuitMonthlyBalance> circuitRows = List.of(
                circuitBalance(CIRCUIT, first, bd("100"), bd("20"), bd("0.89")),
                circuitBalance(CIRCUIT, first.plusMonths(1), bd("100"), bd("20"), minimumCoverage),
                circuitBalance(CIRCUIT, first.plusMonths(2), bd("100"), bd("20"), bd("0.91")),
                circuitBalance(CIRCUIT, first.plusMonths(3), bd("100"), bd("20"), bd("0.89")),
                incompleteCircuit(first.plusMonths(4)),
                circuitBalance(CIRCUIT, first.plusMonths(5), bd("100"), bd("20"), bd("0.95")));

        R7Result classified = SERVICE.classify(result(request, transformerRows, circuitRows), request);

        List<EnergyClassification> expected = List.of(EnergyClassification.NOT_EVALUABLE,
                EnergyClassification.WATCH, EnergyClassification.CRITICAL,
                EnergyClassification.NOT_EVALUABLE, EnergyClassification.NOT_EVALUABLE,
                EnergyClassification.WATCH);
        assertEquals(expected, classified.transformerBalances().stream()
                .map(TransformerMonthlyBalance::classification).toList());
        assertEquals(expected, classified.circuitBalances().stream()
                .map(CircuitMonthlyBalance::classification).toList());
        assertEquals(bd("20"), classified.transformerBalances().getFirst().lossKwh());
        assertEquals(bd("0.89"), classified.transformerBalances().getFirst().coverageFraction());
        assertEquals(BalanceQualityStatus.VALID, classified.transformerBalances().getFirst().qualityStatus());
        assertEquals(BalanceQualityStatus.VALID, classified.circuitBalances().getFirst().qualityStatus());
    }

    @Test
    void classificationIsIndependentForEachTransformerAndCircuit() {
        CircuitId secondCircuit = new CircuitId("C-02");
        TransformerId secondTransformer = new TransformerId("T-02");
        TopologySnapshot topology = topology(TOPOLOGY_VERSION, List.of(CIRCUIT, secondCircuit),
                List.of(new Transformer(TRANSFORMER, CIRCUIT), new Transformer(secondTransformer, secondCircuit)));
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 2, "separate-series");
        R7Request request = request(topology, first, first.plusMonths(1), policy);
        List<TransformerMonthlyBalance> transformerRows = new ArrayList<>();
        List<CircuitMonthlyBalance> circuitRows = new ArrayList<>();
        for (YearMonth month : List.of(first, first.plusMonths(1))) {
            transformerRows.add(transformerBalance(TRANSFORMER, CIRCUIT, month, bd("100"), bd("20")));
            transformerRows.add(transformerBalance(secondTransformer, secondCircuit, month, bd("100"), bd("5")));
            circuitRows.add(circuitBalance(CIRCUIT, month, bd("100"), bd("5")));
            circuitRows.add(circuitBalance(secondCircuit, month, bd("100"), bd("20")));
        }

        R7Result actual = SERVICE.classify(result(request, transformerRows, circuitRows), request);

        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.CRITICAL),
                classificationsForTransformer(actual, TRANSFORMER));
        assertEquals(List.of(EnergyClassification.NORMAL, EnergyClassification.NORMAL),
                classificationsForTransformer(actual, secondTransformer));
        assertEquals(List.of(EnergyClassification.NORMAL, EnergyClassification.NORMAL),
                classificationsForCircuit(actual, CIRCUIT));
        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.CRITICAL),
                classificationsForCircuit(actual, secondCircuit));
    }

    @Test
    void policyParametersAreExplicitAndCanChangeTheClassification() {
        YearMonth first = YearMonth.of(2025, 1);
        TopologySnapshot topology = singleEntityTopology();
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("12")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("12")));
        R7Policy lenient = policy("10", 2, "explicit-policy-lenient");
        R7Policy strict = policy("15", 2, "explicit-policy-strict");

        R7Result lenientResult = SERVICE.classify(result(request(topology, first, first.plusMonths(1), lenient),
                rows, List.of()), request(topology, first, first.plusMonths(1), lenient));
        R7Result strictResult = SERVICE.classify(result(request(topology, first, first.plusMonths(1), strict),
                rows, List.of()), request(topology, first, first.plusMonths(1), strict));

        assertEquals(List.of(EnergyClassification.WATCH, EnergyClassification.CRITICAL),
                lenientResult.transformerBalances().stream().map(TransformerMonthlyBalance::classification).toList());
        assertEquals(List.of(EnergyClassification.NORMAL, EnergyClassification.NORMAL),
                strictResult.transformerBalances().stream().map(TransformerMonthlyBalance::classification).toList());
    }

    @Test
    void resultAndRequestMustMatchDataPolicyTopologyAndNormalizationVersions() {
        YearMonth month = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 1, "version-policy");
        R7Request request = request(singleEntityTopology(), month, month, policy);
        TransformerMonthlyBalance row = transformerBalance(TRANSFORMER, CIRCUIT, month, bd("100"), bd("20"));
        R7Result matching = result(request, List.of(row), List.of());

        assertThrows(IllegalArgumentException.class, () -> SERVICE.classify(
                new R7Result(new DataVersion("other-data"), matching.topologyVersion(), matching.normalizationPolicyVersion(),
                        matching.policyVersion(), matching.reportingZone(), matching.firstMonth(), matching.lastMonth(),
                        matching.transformerBalances(), matching.circuitBalances()), request));
        assertThrows(IllegalArgumentException.class, () -> SERVICE.classify(
                new R7Result(matching.dataVersion(), matching.topologyVersion(), matching.normalizationPolicyVersion(),
                        new R7PolicyVersion("other-policy"), matching.reportingZone(), matching.firstMonth(), matching.lastMonth(),
                        matching.transformerBalances(), matching.circuitBalances()), request));
        assertThrows(IllegalArgumentException.class, () -> SERVICE.classify(
                new R7Result(matching.dataVersion(), new TopologyVersion("other-topology"),
                        matching.normalizationPolicyVersion(), matching.policyVersion(), matching.reportingZone(),
                        matching.firstMonth(), matching.lastMonth(), matching.transformerBalances(), matching.circuitBalances()), request));
        assertThrows(IllegalArgumentException.class, () -> SERVICE.classify(
                new R7Result(matching.dataVersion(), matching.topologyVersion(),
                        new NormalizationPolicyVersion("other-normalization"), matching.policyVersion(), matching.reportingZone(),
                        matching.firstMonth(), matching.lastMonth(), matching.transformerBalances(), matching.circuitBalances()), request));
    }

    @Test
    void rejectsRowsForForeignOrMismatchedTopologyEntities() {
        YearMonth month = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 1, "foreign-entity");
        R7Request request = request(singleEntityTopology(), month, month, policy);
        TransformerMonthlyBalance foreignCircuit = transformerBalance(TRANSFORMER,
                new CircuitId("C-FOREIGN"), month, bd("100"), bd("20"));
        CircuitMonthlyBalance foreignCircuitRow = circuitBalance(new CircuitId("C-FOREIGN"),
                month, bd("100"), bd("20"));

        assertThrows(IllegalArgumentException.class, () -> SERVICE.classify(
                result(request, List.of(foreignCircuit), List.of()), request));
        assertThrows(IllegalArgumentException.class, () -> SERVICE.classify(
                result(request, List.of(), List.of(foreignCircuitRow)), request));
    }

    @Test
    void duplicateEntityMonthRowsAreRejectedBeforeClassification() {
        YearMonth month = YearMonth.of(2025, 1);
        R7Request request = request(singleEntityTopology(), month, month, policy("15", 1, "duplicate"));
        TransformerMonthlyBalance row = transformerBalance(TRANSFORMER, CIRCUIT, month, bd("100"), bd("20"));

        assertThrows(IllegalArgumentException.class, () -> result(request, List.of(row, row), List.of()));
    }

    @Test
    void outOfOrderRowsAreSortedAndProduceSameClassification() {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 3, "order-independent");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(2), policy);
        List<TransformerMonthlyBalance> ordered = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("20")));

        R7Result forward = SERVICE.classify(result(request, ordered, List.of()), request);
        List<TransformerMonthlyBalance> reversed = new ArrayList<>(ordered);
        java.util.Collections.reverse(reversed);
        R7Result backward = SERVICE.classify(result(request, reversed, List.of()), request);

        assertEquals(forward, backward);
    }

    @Test
    void classificationPreservesInputEnergiesFlagsAndDoesNotMutateOriginalResult() {
        YearMonth month = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 1, "preserve-input");
        R7Request request = request(singleEntityTopology(), month, month, policy);
        TransformerMonthlyBalance original = new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, month,
                bd("100"), bd("80"), bd("20"), bd("20.000000"), 1, 1, BigDecimal.ONE,
                BalanceQualityStatus.VALID, Set.of(QualityFlag.INPUT_REORDERED), EnergyClassification.NOT_EVALUABLE);
        R7Result input = result(request, List.of(original), List.of());

        TransformerMonthlyBalance classified = SERVICE.classify(input, request).transformerBalances().getFirst();

        assertEquals(EnergyClassification.NOT_EVALUABLE, input.transformerBalances().getFirst().classification());
        assertEquals(EnergyClassification.CRITICAL, classified.classification());
        assertEquals(original.macroKwh(), classified.macroKwh());
        assertEquals(original.smartKwh(), classified.smartKwh());
        assertEquals(original.lossKwh(), classified.lossKwh());
        assertEquals(original.lossPct(), classified.lossPct());
        assertEquals(original.qualityFlags(), classified.qualityFlags());
        assertEquals(original.qualityStatus(), classified.qualityStatus());
    }

    @Test
    void concurrentIndependentCallsAreDeterministic() throws Exception {
        YearMonth first = YearMonth.of(2025, 1);
        R7Policy policy = policy("15", 3, "concurrent-pure");
        R7Request request = request(singleEntityTopology(), first, first.plusMonths(2), policy);
        List<TransformerMonthlyBalance> rows = List.of(
                transformerBalance(TRANSFORMER, CIRCUIT, first, bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(1), bd("100"), bd("20")),
                transformerBalance(TRANSFORMER, CIRCUIT, first.plusMonths(2), bd("100"), bd("20")));
        R7Result input = result(request, rows, List.of());
        R7Result expected = SERVICE.classify(input, request);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Future<R7Result>> calls = new ArrayList<>();
            for (int index = 0; index < 20; index++) {
                calls.add(executor.submit(() -> SERVICE.classify(input, request)));
            }
            for (Future<R7Result> call : calls) {
                assertEquals(expected, call.get(5, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static R7Policy policy(String threshold, int consecutiveMonths, String version) {
        return new R7Policy(new R7PolicyVersion(version), BigDecimal.ONE, bd(threshold),
                consecutiveMonths, 6, RoundingMode.HALF_EVEN);
    }

    private static R7Request request(TopologySnapshot topology, YearMonth first, YearMonth last, R7Policy policy) {
        return new R7Request(DATA, topology.topologyVersion(), NORMALIZATION, first, last,
                UTC, topology, List.of(), policy);
    }

    private static TopologySnapshot singleEntityTopology() {
        return topology(TOPOLOGY_VERSION, List.of(CIRCUIT), List.of(new Transformer(TRANSFORMER, CIRCUIT)));
    }

    private static TopologySnapshot topology(TopologyVersion version, List<CircuitId> circuits,
                                             List<Transformer> transformers) {
        return new TopologySnapshot(version,
                circuits.stream().map(Circuit::new).toList(), transformers,
                List.of(), List.of(), List.of());
    }

    private static R7Result result(R7Request request, List<TransformerMonthlyBalance> transformers,
                                   List<CircuitMonthlyBalance> circuits) {
        return new R7Result(request.dataVersion(), request.topologyVersion(), request.normalizationPolicyVersion(),
                request.policy().policyVersion(), request.reportingZone(), request.firstMonth(), request.lastMonth(),
                transformers, circuits);
    }

    private static TransformerMonthlyBalance transformerBalance(TransformerId transformer, CircuitId circuit,
                                                                 YearMonth month, BigDecimal macro, BigDecimal loss) {
        return transformerBalance(transformer, circuit, month, macro, loss, BigDecimal.ONE);
    }

    private static TransformerMonthlyBalance transformerBalance(TransformerId transformer, CircuitId circuit,
                                                                 YearMonth month, BigDecimal macro, BigDecimal loss,
                                                                 BigDecimal coverage) {
        BigDecimal smart = macro.subtract(loss);
        BigDecimal percentage = loss.multiply(bd("100")).divide(macro, 6, RoundingMode.HALF_EVEN);
        return new TransformerMonthlyBalance(transformer, circuit, month, macro, smart, loss, percentage,
                1, 1, coverage, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NOT_EVALUABLE);
    }

    private static CircuitMonthlyBalance circuitBalance(CircuitId circuit, YearMonth month,
                                                        BigDecimal macro, BigDecimal loss) {
        return circuitBalance(circuit, month, macro, loss, BigDecimal.ONE);
    }

    private static CircuitMonthlyBalance circuitBalance(CircuitId circuit, YearMonth month,
                                                        BigDecimal macro, BigDecimal loss, BigDecimal coverage) {
        BigDecimal smart = macro.subtract(loss);
        BigDecimal percentage = loss.multiply(bd("100")).divide(macro, 6, RoundingMode.HALF_EVEN);
        return new CircuitMonthlyBalance(circuit, month, macro, smart, loss, percentage,
                1, 1, coverage, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NOT_EVALUABLE);
    }

    private static TransformerMonthlyBalance incompleteTransformer(YearMonth month) {
        return new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, month,
                null, null, null, null, 1, 0, null, BalanceQualityStatus.INCOMPLETE,
                Set.of(QualityFlag.COVERAGE_UNKNOWN), EnergyClassification.NOT_EVALUABLE);
    }

    private static CircuitMonthlyBalance incompleteCircuit(YearMonth month) {
        return new CircuitMonthlyBalance(CIRCUIT, month,
                null, null, null, null, 1, 0, null, BalanceQualityStatus.INCOMPLETE,
                Set.of(QualityFlag.COVERAGE_UNKNOWN), EnergyClassification.NOT_EVALUABLE);
    }

    private static TransformerMonthlyBalance invalidTransformer(YearMonth month) {
        return new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, month,
                null, null, null, null, 1, 1, null, BalanceQualityStatus.INVALID,
                Set.of(QualityFlag.DUPLICATE_CONFLICT), EnergyClassification.NOT_EVALUABLE);
    }

    private static TransformerMonthlyBalance zeroMacroTransformer(YearMonth month) {
        return new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, month,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, 1, 1, BigDecimal.ONE,
                BalanceQualityStatus.ZERO_MACRO, Set.of(QualityFlag.ZERO_MACRO_INPUT),
                EnergyClassification.NOT_EVALUABLE);
    }

    private static TransformerMonthlyBalance negativeResidualTransformer(YearMonth month) {
        return new TransformerMonthlyBalance(TRANSFORMER, CIRCUIT, month,
                bd("100"), bd("120"), bd("-20"), bd("-20"), 1, 1, BigDecimal.ONE,
                BalanceQualityStatus.REVIEW_REQUIRED,
                Set.of(QualityFlag.NEGATIVE_RESIDUAL, QualityFlag.REVIEW_REQUIRED),
                EnergyClassification.NOT_EVALUABLE);
    }

    private static Properties loadFixture() throws IOException {
        Properties properties = new Properties();
        try (var stream = EnergyClassificationServiceTest.class.getResourceAsStream(
                "/fixtures/r7/at-17-energy-classification.properties")) {
            assertNotNull(stream, "AT-17 synthetic fixture must be on the test classpath");
            properties.load(stream);
        }
        return properties;
    }

    private static List<EnergyClassification> classificationsForTransformer(R7Result result, TransformerId id) {
        return result.transformerBalances().stream().filter(balance -> balance.transformerId().equals(id))
                .map(TransformerMonthlyBalance::classification).toList();
    }

    private static List<EnergyClassification> classificationsForCircuit(R7Result result, CircuitId id) {
        return result.circuitBalances().stream().filter(balance -> balance.circuitId().equals(id))
                .map(CircuitMonthlyBalance::classification).toList();
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
