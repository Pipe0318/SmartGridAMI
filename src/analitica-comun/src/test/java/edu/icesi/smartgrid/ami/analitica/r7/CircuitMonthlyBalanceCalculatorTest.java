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
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CircuitMonthlyBalanceCalculatorTest {
    private static final YearMonth JANUARY = YearMonth.of(2025, 1);
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final Instant ASSOCIATION_START = Instant.parse("2020-01-01T00:00:00Z");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-test-1");

    private final CircuitMonthlyBalanceCalculator calculator = new CircuitMonthlyBalanceCalculator();

    @Test
    void at16ConsolidatesEnergiesInsteadOfAveragingTransformerPercentagesAndIgnoresInputOrder() throws IOException {
        Properties fixture = load("at-16-circuit-balance.properties");
        CircuitCase scenario = at16Case(fixture);

        CircuitMonthlyBalance actual = calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC);

        assertDecimal(fixture.getProperty("complete.expected_macro_kwh"), actual.macroKwh());
        assertDecimal(fixture.getProperty("complete.expected_smart_kwh"), actual.smartKwh());
        assertDecimal(fixture.getProperty("complete.expected_loss_kwh"), actual.lossKwh());
        assertDecimal(fixture.getProperty("complete.expected_loss_pct"), actual.lossPct());
        assertEquals(BalanceQualityStatus.VALID, actual.qualityStatus());
        assertEquals(EnergyClassification.NOT_EVALUABLE, actual.classification(),
                "classification belongs to T07");

        BigDecimal incorrectMean = new BigDecimal("12.5");
        assertNotEquals(0, actual.lossPct().compareTo(incorrectMean),
                "the circuit percentage must not be the mean of transformer percentages 20% and 5%");

        CircuitBalanceInput reversed = new CircuitBalanceInput(scenario.input().circuitId(), scenario.input().month(),
                scenario.input().expectedTransformerIds(),
                List.of(scenario.input().transformerInputs().get(1), scenario.input().transformerInputs().get(0)));
        assertEquals(actual, calculator.calculate(reversed, scenario.topology(), policy(BigDecimal.ONE), UTC));
    }

    @Test
    void missingExpectedTransformerMakesCircuitIncompleteWithoutSubtotal() throws IOException {
        Properties fixture = load("at-16-circuit-balance.properties");
        YearMonth month = YearMonth.parse(fixture.getProperty("incomplete.month"));
        CircuitCase complete = at16Case(fixture, month);
        TransformerId missing = complete.input().expectedTransformerIds().get(1);
        CircuitBalanceInput input = new CircuitBalanceInput(complete.input().circuitId(), complete.input().month(),
                complete.input().expectedTransformerIds(), List.of(complete.input().transformerInputs().getFirst()));

        CircuitMonthlyBalance actual = calculator.calculate(input, complete.topology(), policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.valueOf(fixture.getProperty("incomplete.expected_quality_status")),
                actual.qualityStatus());
        assertEquals(Integer.parseInt(fixture.getProperty("incomplete.expected_transformer_count")),
                actual.expectedTransformerCount());
        assertEquals(Integer.parseInt(fixture.getProperty("incomplete.observed_transformer_count")),
                actual.observedTransformerCount());
        assertTrue(input.expectedTransformerIds().contains(missing));
        assertTrue(actual.qualityFlags().contains(QualityFlag.MISSING_EXPECTED_TRANSFORMER));
        assertNull(actual.macroKwh());
        assertNull(actual.smartKwh());
        assertNull(actual.lossKwh());
        assertNull(actual.lossPct());
    }

    @Test
    void incompleteTransformerResultPropagatesToCircuit() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macro = new MeterId("M-01");
        MeterId smart = new MeterId("SM-01");
        TransformerBalanceInput transformerInput = transformerInput(circuit, transformer, JANUARY,
                macro, new BigDecimal("100"), NORMALIZATION,
                List.of(smart), List.of(reading(smart, "A-SM-01", new BigDecimal("80"), new BigDecimal("0.94"),
                        EnergyQualityStatus.VALID, Set.of())));
        TopologySnapshot topology = topology(circuit, List.of(transformer), List.of(transformerInput));
        CircuitBalanceInput input = new CircuitBalanceInput(circuit, JANUARY, List.of(transformer), List.of(transformerInput));

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(new BigDecimal("0.95")), UTC);

        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.COVERAGE_INCOMPLETE));
        assertNull(actual.lossKwh());
        assertNull(actual.lossPct());
    }

    @Test
    void invalidTransformerResultMakesCircuitInvalidWithoutTotals() {
        CircuitCase scenario = singleCase(new BigDecimal("100"), new BigDecimal("-1"),
                BigDecimal.ONE, EnergyQualityStatus.INVALID, Set.of(QualityFlag.NEGATIVE_INPUT_ENERGY));

        CircuitMonthlyBalance actual = calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INVALID, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.NEGATIVE_INPUT_ENERGY));
        assertNull(actual.macroKwh());
        assertNull(actual.lossKwh());
    }

    @Test
    void duplicateExpectedTransformersAndDuplicateTransformerInputsAreRejected() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        TransformerBalanceInput row = singleTransformerInput(circuit, transformer, new BigDecimal("100"),
                new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());

        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(circuit, JANUARY,
                List.of(transformer, transformer), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(circuit, JANUARY,
                List.of(transformer), List.of(row, row)));
    }

    @Test
    void transformerOwnedByAnotherCircuitIsATopologyConflict() {
        CircuitId requestedCircuit = new CircuitId("C-01");
        CircuitId actualCircuit = new CircuitId("C-02");
        TransformerId foreignTransformer = new TransformerId("T-02");
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("topology-foreign"),
                List.of(new Circuit(requestedCircuit), new Circuit(actualCircuit)),
                List.of(new Transformer(foreignTransformer, actualCircuit)), List.of(), List.of(), List.of());
        CircuitBalanceInput input = new CircuitBalanceInput(requestedCircuit, JANUARY,
                List.of(foreignTransformer), List.of());

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INVALID, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.TOPOLOGY_CONFLICT));
        assertNull(actual.lossKwh());
    }

    @Test
    void circuitWithoutTransformersIsNotSilentlyReportedAsZero() {
        CircuitId circuit = new CircuitId("C-EMPTY");
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("topology-empty"),
                List.of(new Circuit(circuit)), List.of(), List.of(), List.of(), List.of());
        CircuitBalanceInput input = new CircuitBalanceInput(circuit, JANUARY, List.of(), List.of());

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN));
        assertNull(actual.macroKwh());
        assertNull(actual.smartKwh());
        assertNull(actual.lossKwh());
        assertNull(actual.lossPct());
    }

    @Test
    void zeroCircuitMacroPreservesAbsoluteLossAndNullPercentage() {
        CircuitCase scenario = singleCase(BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());

        CircuitMonthlyBalance actual = calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.ZERO_MACRO, actual.qualityStatus());
        assertDecimal("0", actual.lossKwh());
        assertNull(actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.ZERO_MACRO_INPUT));
    }

    @Test
    void zeroMacroMemberIsNotAllowedToMakeCircuitClassificationEvaluable() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId t1 = new TransformerId("T-01");
        TransformerId t2 = new TransformerId("T-02");
        TransformerBalanceInput zeroMember = singleTransformerInput(circuit, t1, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TransformerBalanceInput positiveMember = singleTransformerInput(circuit, t2, new BigDecimal("100"),
                new BigDecimal("90"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TopologySnapshot topology = topology(circuit, List.of(t1, t2), List.of(zeroMember, positiveMember));
        CircuitBalanceInput input = new CircuitBalanceInput(circuit, JANUARY, List.of(t1, t2),
                List.of(zeroMember, positiveMember));

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.REVIEW_REQUIRED, actual.qualityStatus());
        assertDecimal("100", actual.macroKwh());
        assertDecimal("90", actual.smartKwh());
        assertDecimal("10", actual.lossKwh());
        assertDecimal("10", actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.ZERO_MACRO_INPUT));
        assertTrue(actual.qualityFlags().contains(QualityFlag.REVIEW_REQUIRED));
    }

    @Test
    void transformerWithUnconfirmedEmptySmartPopulationKeepsCircuitIncomplete() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-EMPTY");
        MeterId macro = new MeterId("M-EMPTY");
        TransformerBalanceInput transformerInput = new TransformerBalanceInput(transformer, circuit, JANUARY,
                List.of(), Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION,
                "A-M-EMPTY", transformer, JANUARY, new BigDecimal("100"), BigDecimal.ONE,
                EnergyQualityStatus.VALID, Set.of())), List.of());
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("topology-empty-population"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)),
                List.of(new MacroMeter(macro)), List.of(),
                List.of(association("A-M-EMPTY", macro, MeterKind.TRANSFORMER_MACRO_METER,
                        transformer, ASSOCIATION_START, Optional.empty())));
        CircuitBalanceInput input = new CircuitBalanceInput(circuit, JANUARY,
                List.of(transformer), List.of(transformerInput));

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.NO_ASSOCIATED_SMART_METERS));
        assertTrue(actual.qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN));
        assertNull(actual.lossKwh());
    }

    @Test
    void negativeCircuitResidualIsPreservedAndRequiresReview() {
        CircuitCase scenario = singleCase(new BigDecimal("100"), new BigDecimal("120"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());

        CircuitMonthlyBalance actual = calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.REVIEW_REQUIRED, actual.qualityStatus());
        assertDecimal("-20", actual.lossKwh());
        assertDecimal("-20", actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.NEGATIVE_RESIDUAL));
        assertTrue(actual.qualityFlags().contains(QualityFlag.REVIEW_REQUIRED));
    }

    @Test
    void negativeMemberResidualFlagsRemainVisibleWhenCircuitResidualIsZero() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId t1 = new TransformerId("T-01");
        TransformerId t2 = new TransformerId("T-02");
        TransformerBalanceInput first = singleTransformerInput(circuit, t1, new BigDecimal("100"),
                new BigDecimal("120"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TransformerBalanceInput second = singleTransformerInput(circuit, t2, new BigDecimal("300"),
                new BigDecimal("280"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TopologySnapshot topology = topology(circuit, List.of(t1, t2), List.of(first, second));
        CircuitBalanceInput input = new CircuitBalanceInput(circuit, JANUARY, List.of(t1, t2), List.of(first, second));

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.REVIEW_REQUIRED, actual.qualityStatus());
        assertDecimal("400", actual.macroKwh());
        assertDecimal("400", actual.smartKwh());
        assertDecimal("0", actual.lossKwh());
        assertDecimal("0", actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.NEGATIVE_RESIDUAL));
        assertTrue(actual.qualityFlags().contains(QualityFlag.REVIEW_REQUIRED));
    }

    @Test
    void temporalTransformerAssociationChangePropagatesIncompleteQuality() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macro1 = new MeterId("M-01");
        MeterId macro2 = new MeterId("M-02");
        MeterId smart = new MeterId("SM-01");
        Instant midMonth = Instant.parse("2025-01-16T00:00:00Z");
        TransformerBalanceInput transformerInput = new TransformerBalanceInput(transformer, circuit, JANUARY,
                List.of(smart), Optional.of(energy(macro1, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION,
                "A-M-01", transformer, JANUARY, new BigDecimal("100"), BigDecimal.ONE,
                EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart, MeterKind.SMART_METER, NORMALIZATION, "A-SM-01", transformer,
                        JANUARY, new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("topology-temporal"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)),
                List.of(new MacroMeter(macro1), new MacroMeter(macro2)), List.of(SmartMeter.withUnknownProfile(smart)),
                List.of(
                        association("A-M-01", macro1, MeterKind.TRANSFORMER_MACRO_METER, transformer,
                                ASSOCIATION_START, Optional.of(midMonth)),
                        association("A-M-02", macro2, MeterKind.TRANSFORMER_MACRO_METER, transformer,
                                midMonth, Optional.empty()),
                        association("A-SM-01", smart, MeterKind.SMART_METER, transformer,
                                ASSOCIATION_START, Optional.empty())));
        CircuitBalanceInput input = new CircuitBalanceInput(circuit, JANUARY, List.of(transformer), List.of(transformerInput));

        CircuitMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.BOUNDARY_UNALLOCATED));
        assertNull(actual.lossKwh());
    }

    @Test
    void circuitInputRejectsPeriodsDifferentFromTheRequestedMonth() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        TransformerBalanceInput wrongMonth = new TransformerBalanceInput(transformer, circuit, JANUARY.plusMonths(1),
                List.of(), Optional.empty(), List.of());

        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(circuit, JANUARY,
                List.of(transformer), List.of(wrongMonth)));
    }

    @Test
    void mixedNormalizationVersionsAcrossTransformersAreRejected() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId t1 = new TransformerId("T-01");
        TransformerId t2 = new TransformerId("T-02");
        TransformerBalanceInput first = singleTransformerInput(circuit, t1, new BigDecimal("100"),
                new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of(), NORMALIZATION);
        TransformerBalanceInput second = singleTransformerInput(circuit, t2, new BigDecimal("100"),
                new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of(),
                new NormalizationPolicyVersion("normalization-test-2"));
        CircuitCase scenario = new CircuitCase(
                topology(circuit, List.of(t1, t2), List.of(first, second)),
                new CircuitBalanceInput(circuit, JANUARY, List.of(t1, t2), List.of(first, second)));

        assertThrows(IllegalArgumentException.class,
                () -> calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC));
    }

    @Test
    void requestEnvelopeRejectsMonthNormalizationAndRowsFromIncompatibleContext() throws IOException {
        CircuitCase scenario = at16Case(load("at-16-circuit-balance.properties"));
        List<MonthlyEnergy> rows = monthlyEnergies(scenario.input());
        R7Request matchingRequest = request(scenario, scenario.input().month(), scenario.input().month(),
                NORMALIZATION, rows);
        CircuitMonthlyBalance direct = calculator.calculate(scenario.input(), scenario.topology(),
                matchingRequest.policy(), UTC);
        assertEquals(direct, calculator.calculate(scenario.input(), matchingRequest));

        R7Request wrongMonth = request(scenario, scenario.input().month().plusMonths(1),
                scenario.input().month().plusMonths(1), NORMALIZATION, List.of());
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(scenario.input(), wrongMonth));

        R7Request wrongNormalization = request(scenario, scenario.input().month(), scenario.input().month(),
                new NormalizationPolicyVersion("normalization-other"), List.of());
        assertThrows(IllegalArgumentException.class,
                () -> calculator.calculate(scenario.input(), wrongNormalization));

        R7Request rowsFromDifferentDataEnvelope = request(scenario, scenario.input().month(),
                scenario.input().month(), NORMALIZATION, List.of());
        assertThrows(IllegalArgumentException.class,
                () -> calculator.calculate(scenario.input(), rowsFromDifferentDataEnvelope));
    }

    @Test
    void explicitPercentageScaleRoundsOnlyTheCircuitPercentage() {
        CircuitCase scenario = singleCase(new BigDecimal("10"), new BigDecimal("8.888"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        R7Policy twoDecimalPlaces = new R7Policy(new R7PolicyVersion("rounding-test"),
                BigDecimal.ONE, BigDecimal.TEN, 2, 2, RoundingMode.HALF_EVEN);

        CircuitMonthlyBalance actual = calculator.calculate(scenario.input(), scenario.topology(), twoDecimalPlaces, UTC);

        assertDecimal("1.112", actual.lossKwh());
        assertDecimal("11.12", actual.lossPct());
    }

    @Test
    void concurrentIndependentCallsReturnEqualResultsAndTerminateExecutor() throws Exception {
        Properties fixture = load("at-16-circuit-balance.properties");
        CircuitCase scenario = at16Case(fixture);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<CircuitMonthlyBalance>> calls = List.of(
                    () -> calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC),
                    () -> calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC),
                    () -> calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC),
                    () -> calculator.calculate(scenario.input(), scenario.topology(), policy(BigDecimal.ONE), UTC));
            List<Future<CircuitMonthlyBalance>> results = executor.invokeAll(calls);
            CircuitMonthlyBalance expected = results.getFirst().get();
            for (Future<CircuitMonthlyBalance> result : results) {
                assertEquals(expected, result.get());
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static CircuitCase at16Case(Properties fixture) {
        return at16Case(fixture, YearMonth.parse(fixture.getProperty("complete.month")));
    }

    private static CircuitCase at16Case(Properties fixture, YearMonth month) {
        CircuitId circuit = new CircuitId(fixture.getProperty("circuit_id"));
        TransformerId t1 = new TransformerId("T-01");
        TransformerId t2 = new TransformerId("T-02");
        MeterId macro1 = new MeterId("M-01");
        MeterId macro2 = new MeterId("M-02");
        MeterId smart1 = new MeterId("SM-01");
        MeterId smart2 = new MeterId("SM-02");
        TransformerBalanceInput first = new TransformerBalanceInput(t1, circuit, month, List.of(smart1),
                Optional.of(energy(macro1, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION,
                        "A-M-01", t1, month, decimal(fixture, "complete.transformer_1_macro_kwh"),
                        BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart1, MeterKind.SMART_METER, NORMALIZATION, "A-SM-01", t1, month,
                        decimal(fixture, "complete.transformer_1_smart_kwh"), BigDecimal.ONE,
                        EnergyQualityStatus.VALID, Set.of())));
        TransformerBalanceInput second = new TransformerBalanceInput(t2, circuit, month, List.of(smart2),
                Optional.of(energy(macro2, MeterKind.TRANSFORMER_MACRO_METER, NORMALIZATION,
                        "A-M-02", t2, month, decimal(fixture, "complete.transformer_2_macro_kwh"),
                        BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart2, MeterKind.SMART_METER, NORMALIZATION, "A-SM-02", t2, month,
                        decimal(fixture, "complete.transformer_2_smart_kwh"), BigDecimal.ONE,
                        EnergyQualityStatus.VALID, Set.of())));
        List<TransformerBalanceInput> inputs = List.of(first, second);
        return new CircuitCase(topology(circuit, List.of(t1, t2), inputs),
                new CircuitBalanceInput(circuit, month, List.of(t1, t2), inputs));
    }

    private static CircuitCase singleCase(BigDecimal macroKwh, BigDecimal smartKwh, BigDecimal coverage,
                                          EnergyQualityStatus smartStatus, Set<QualityFlag> smartFlags) {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        TransformerBalanceInput input = singleTransformerInput(circuit, transformer, macroKwh, smartKwh,
                coverage, smartStatus, smartFlags);
        return new CircuitCase(topology(circuit, List.of(transformer), List.of(input)),
                new CircuitBalanceInput(circuit, JANUARY, List.of(transformer), List.of(input)));
    }

    private static TransformerBalanceInput singleTransformerInput(CircuitId circuit, TransformerId transformer,
                                                                  BigDecimal macroKwh, BigDecimal smartKwh,
                                                                  BigDecimal smartCoverage, EnergyQualityStatus smartStatus,
                                                                  Set<QualityFlag> smartFlags) {
        return singleTransformerInput(circuit, transformer, macroKwh, smartKwh, smartCoverage, smartStatus,
                smartFlags, NORMALIZATION);
    }

    private static TransformerBalanceInput singleTransformerInput(CircuitId circuit, TransformerId transformer,
                                                                  BigDecimal macroKwh, BigDecimal smartKwh,
                                                                  BigDecimal smartCoverage, EnergyQualityStatus smartStatus,
                                                                  Set<QualityFlag> smartFlags,
                                                                  NormalizationPolicyVersion normalization) {
        MeterId macro = new MeterId("M-" + transformer.value());
        MeterId smart = new MeterId("SM-" + transformer.value());
        return transformerInput(circuit, transformer, JANUARY, macro, macroKwh, normalization,
                List.of(smart), List.of(reading(smart, "A-SM-" + transformer.value(), smartKwh,
                        smartCoverage, smartStatus, smartFlags)));
    }

    private static TransformerBalanceInput transformerInput(CircuitId circuit, TransformerId transformer,
                                                             YearMonth month, MeterId macro, BigDecimal macroKwh,
                                                             NormalizationPolicyVersion normalization,
                                                             List<MeterId> expectedSmartIds,
                                                             List<SmartReading> readings) {
        List<MonthlyEnergy> smartEnergies = readings.stream().map(reading -> energy(reading.id(),
                MeterKind.SMART_METER, normalization, reading.associationId(), transformer, month,
                reading.energyKwh(), reading.coverage(), reading.status(), reading.flags())).toList();
        return new TransformerBalanceInput(transformer, circuit, month, expectedSmartIds,
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, normalization,
                        "A-M-" + transformer.value(), transformer, month, macroKwh, BigDecimal.ONE,
                        EnergyQualityStatus.VALID, Set.of())), smartEnergies);
    }

    private static SmartReading reading(MeterId id, String associationId, BigDecimal energyKwh,
                                        BigDecimal coverage, EnergyQualityStatus status, Set<QualityFlag> flags) {
        return new SmartReading(id, associationId, energyKwh, coverage, status, flags);
    }

    private static TopologySnapshot topology(CircuitId circuit, List<TransformerId> transformerIds,
                                             List<TransformerBalanceInput> inputs) {
        return topology(circuit, transformerIds, inputs, List.of(), List.of());
    }

    private static TopologySnapshot topology(CircuitId circuit, List<TransformerId> transformerIds,
                                             List<TransformerBalanceInput> inputs,
                                             List<MeterId> extraMacroIds,
                                             List<TopologyAssociation> extraAssociations) {
        List<MonthlyEnergy> energies = new ArrayList<>();
        for (TransformerBalanceInput input : inputs) {
            input.macroEnergy().ifPresent(energies::add);
            energies.addAll(input.smartEnergies());
        }
        List<MeterId> macroIds = new ArrayList<>(energies.stream()
                .filter(energy -> energy.meterKind() == MeterKind.TRANSFORMER_MACRO_METER)
                .map(MonthlyEnergy::deviceId).distinct().toList());
        extraMacroIds.stream().filter(id -> !macroIds.contains(id)).forEach(macroIds::add);
        List<MeterId> smartIds = energies.stream().filter(energy -> energy.meterKind() == MeterKind.SMART_METER)
                .map(MonthlyEnergy::deviceId).distinct().toList();
        List<TopologyAssociation> associations = new ArrayList<>();
        for (MonthlyEnergy energy : energies) {
            associations.add(association(energy.topologyAssociationId().value(), energy.deviceId(),
                    energy.meterKind(), energy.transformerId(), ASSOCIATION_START, Optional.empty()));
        }
        associations.addAll(extraAssociations);
        return new TopologySnapshot(new TopologyVersion("topology-test-1"), List.of(new Circuit(circuit)),
                transformerIds.stream().map(id -> new Transformer(id, circuit)).toList(),
                macroIds.stream().map(MacroMeter::new).toList(), smartIds.stream().map(SmartMeter::withUnknownProfile).toList(),
                associations);
    }

    private static TopologyAssociation association(String id, MeterId meter, MeterKind kind,
                                                  TransformerId transformer, Instant start,
                                                  Optional<Instant> end) {
        return new TopologyAssociation(new AssociationId(id), meter, kind, transformer, start, end);
    }

    private static MonthlyEnergy energy(MeterId meter, MeterKind kind, NormalizationPolicyVersion normalization,
                                        String associationId, TransformerId transformer, YearMonth month,
                                        BigDecimal kwh, BigDecimal coverage, EnergyQualityStatus status,
                                        Set<QualityFlag> flags) {
        return new MonthlyEnergy(meter, kind, normalization, new AssociationId(associationId), transformer,
                month, kwh, coverage, status, flags);
    }

    private static R7Policy policy(BigDecimal minimumCoverage) {
        return new R7Policy(new R7PolicyVersion("circuit-policy-test"), minimumCoverage,
                BigDecimal.TEN, 3, 6, RoundingMode.HALF_EVEN);
    }

    private static R7Request request(CircuitCase scenario, YearMonth firstMonth, YearMonth lastMonth,
                                     NormalizationPolicyVersion normalization, List<MonthlyEnergy> rows) {
        return new R7Request(new DataVersion("data-version-test"), scenario.topology().topologyVersion(),
                normalization, firstMonth, lastMonth, UTC, scenario.topology(), rows, policy(BigDecimal.ONE));
    }

    private static List<MonthlyEnergy> monthlyEnergies(CircuitBalanceInput input) {
        List<MonthlyEnergy> energies = new ArrayList<>();
        for (TransformerBalanceInput transformerInput : input.transformerInputs()) {
            transformerInput.macroEnergy().ifPresent(energies::add);
            energies.addAll(transformerInput.smartEnergies());
        }
        return List.copyOf(energies);
    }

    private static Properties load(String filename) throws IOException {
        try (var stream = CircuitMonthlyBalanceCalculatorTest.class.getResourceAsStream("/fixtures/r7/" + filename)) {
            assertNotNull(stream, "missing fixture " + filename);
            Properties properties = new Properties();
            properties.load(stream);
            return properties;
        }
    }

    private static BigDecimal decimal(Properties fixture, String key) {
        return new BigDecimal(fixture.getProperty(key));
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but was " + actual);
    }

    private record CircuitCase(TopologySnapshot topology, CircuitBalanceInput input) { }
    private record SmartReading(MeterId id, String associationId, BigDecimal energyKwh,
                                BigDecimal coverage, EnergyQualityStatus status, Set<QualityFlag> flags) { }
}
