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

class TransformerMonthlyBalanceCalculatorTest {
    private static final YearMonth JANUARY = YearMonth.of(2025, 1);
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-test-1");
    private static final Instant ASSOCIATION_START = Instant.parse("2020-01-01T00:00:00Z");

    private final TransformerMonthlyBalanceCalculator calculator = new TransformerMonthlyBalanceCalculator();

    @Test
    void at14CalculatesTransformerBalanceAgainstIndependentFixtureOracle() throws IOException {
        Properties fixture = load("at-14-transformer-balance.properties");
        YearMonth month = YearMonth.parse(fixture.getProperty("month"));
        CircuitId circuitId = new CircuitId(fixture.getProperty("circuit_id"));
        TransformerId transformerId = new TransformerId(fixture.getProperty("transformer_id"));
        MeterId macroId = new MeterId("M-01");
        MeterId smart1Id = new MeterId(fixture.getProperty("smart_1_id"));
        MeterId smart2Id = new MeterId(fixture.getProperty("smart_2_id"));
        TopologySnapshot topology = topology(circuitId, transformerId, macroId,
                List.of(smart1Id, smart2Id));
        TransformerBalanceInput input = input(transformerId, circuitId, month,
                List.of(smart1Id, smart2Id), Optional.of(energy(macroId, MeterKind.TRANSFORMER_MACRO_METER,
                        "A-M-01", transformerId, month, decimal(fixture, "macro_kwh"), BigDecimal.ONE,
                        EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart1Id, MeterKind.SMART_METER, "A-" + smart1Id.value(), transformerId,
                                month, decimal(fixture, "smart_1_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of()),
                        energy(smart2Id, MeterKind.SMART_METER, "A-" + smart2Id.value(), transformerId,
                                month, decimal(fixture, "smart_2_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertDecimal(fixture, "expected_macro_kwh", actual.macroKwh());
        assertDecimal(fixture, "expected_smart_kwh", actual.smartKwh());
        assertDecimal(fixture, "expected_loss_kwh", actual.lossKwh());
        assertDecimal(fixture, "expected_loss_pct", actual.lossPct());
        assertEquals(BalanceQualityStatus.valueOf(fixture.getProperty("expected_quality_status")), actual.qualityStatus());
        assertEquals(EnergyClassification.NOT_EVALUABLE, actual.classification(),
                "classification belongs to the later T07 task");
        assertEquals(2, actual.expectedSmartMeterCount());
        assertEquals(2, actual.observedSmartMeterCount());

        TransformerBalanceInput reversed = input(transformerId, circuitId, month,
                List.of(smart2Id, smart1Id),
                Optional.of(energy(macroId, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformerId,
                        month, decimal(fixture, "macro_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart2Id, MeterKind.SMART_METER, "A-" + smart2Id.value(), transformerId,
                                month, decimal(fixture, "smart_2_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of()),
                        energy(smart1Id, MeterKind.SMART_METER, "A-" + smart1Id.value(), transformerId,
                                month, decimal(fixture, "smart_1_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));
        assertEquals(actual, calculator.calculate(reversed, topology, policy(BigDecimal.ONE), UTC),
                "input row ordering must not change the monthly balance");
    }

    @Test
    void at15ZeroMacroPreservesAbsoluteResidualAndNullPercentage() throws IOException {
        Properties fixture = load("at-15-quality-boundaries.properties");
        YearMonth month = YearMonth.parse(fixture.getProperty("zero.month"));
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-ZERO");
        MeterId macro = new MeterId("M-ZERO");
        MeterId smart = new MeterId("SM-ZERO");
        TopologySnapshot topology = topology(circuit, transformer, macro, List.of(smart));
        TransformerBalanceInput input = input(transformer, circuit, month, List.of(smart),
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        month, decimal(fixture, "zero.macro_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart, MeterKind.SMART_METER, "A-" + smart.value(), transformer,
                        month, decimal(fixture, "zero.smart_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.valueOf(fixture.getProperty("zero.expected_quality_status")), actual.qualityStatus());
        assertDecimal(fixture, "zero.loss_kwh", actual.lossKwh());
        assertNull(actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.ZERO_MACRO_INPUT));
    }

    @Test
    void at15MissingExpectedMeterDoesNotBecomeZeroOrPublishTotals() throws IOException {
        Properties fixture = load("at-15-quality-boundaries.properties");
        YearMonth month = YearMonth.parse(fixture.getProperty("missing.month"));
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-MISSING");
        MeterId macro = new MeterId("M-MISSING");
        MeterId smart1 = new MeterId("SM-MISSING-1");
        MeterId smart2 = new MeterId("SM-MISSING-2");
        TopologySnapshot topology = topology(circuit, transformer, macro, List.of(smart1, smart2));
        TransformerBalanceInput input = input(transformer, circuit, month, List.of(smart1, smart2),
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        month, decimal(fixture, "missing.macro_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart1, MeterKind.SMART_METER, "A-" + smart1.value(), transformer,
                        month, new BigDecimal("450"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.valueOf(fixture.getProperty("missing.expected_quality_status")), actual.qualityStatus());
        assertNull(actual.macroKwh());
        assertNull(actual.smartKwh());
        assertNull(actual.lossKwh());
        assertNull(actual.lossPct());
        assertEquals(2, actual.expectedSmartMeterCount());
        assertEquals(1, actual.observedSmartMeterCount());
        assertTrue(actual.qualityFlags().contains(QualityFlag.MISSING_EXPECTED_SMART_METER));
    }

    @Test
    void at15NegativeResidualIsPreservedAndMarkedForReview() throws IOException {
        Properties fixture = load("at-15-quality-boundaries.properties");
        YearMonth month = YearMonth.parse(fixture.getProperty("negative.month"));
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-NEGATIVE");
        MeterId macro = new MeterId("M-NEGATIVE");
        MeterId smart = new MeterId("SM-NEGATIVE");
        TopologySnapshot topology = topology(circuit, transformer, macro, List.of(smart));
        TransformerBalanceInput input = input(transformer, circuit, month, List.of(smart),
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        month, decimal(fixture, "negative.macro_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart, MeterKind.SMART_METER, "A-" + smart.value(), transformer,
                        month, decimal(fixture, "negative.smart_kwh"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.valueOf(fixture.getProperty("negative.expected_quality_status")), actual.qualityStatus());
        assertDecimal(fixture, "negative.loss_kwh", actual.lossKwh());
        assertDecimal(fixture, "negative.loss_pct", actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.NEGATIVE_RESIDUAL));
        assertTrue(actual.qualityFlags().contains(QualityFlag.REVIEW_REQUIRED));
        assertEquals(EnergyClassification.NOT_EVALUABLE, actual.classification());
    }

    @Test
    void knownZeroSmartEnergyIsValidAndRemainsDifferentFromMissingEnergy() {
        TransformerBalanceInput input = singleMeterInput(new BigDecimal("100"), BigDecimal.ZERO,
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TransformerMonthlyBalance actual = calculator.calculate(input, singleMeterTopology(), policy(BigDecimal.ONE), UTC);
        assertEquals(BalanceQualityStatus.VALID, actual.qualityStatus());
        assertDecimal("100", actual.macroKwh());
        assertDecimal("0", actual.smartKwh());
        assertDecimal("100", actual.lossKwh());
        assertDecimal("100", actual.lossPct());
    }

    @Test
    void zeroMacroWithPositiveSmartEnergyPreservesResidualAndRequiresReview() {
        TransformerBalanceInput input = singleMeterInput(BigDecimal.ZERO, new BigDecimal("15"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());

        TransformerMonthlyBalance actual = calculator.calculate(input, singleMeterTopology(), policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.ZERO_MACRO, actual.qualityStatus());
        assertDecimal("-15", actual.lossKwh());
        assertNull(actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.ZERO_MACRO_INPUT));
        assertTrue(actual.qualityFlags().contains(QualityFlag.NEGATIVE_RESIDUAL));
        assertTrue(actual.qualityFlags().contains(QualityFlag.REVIEW_REQUIRED));
    }

    @Test
    void coverageBelowExplicitMinimumMakesTheBalanceIncomplete() {
        TransformerBalanceInput input = singleMeterInput(new BigDecimal("100"), new BigDecimal("80"),
                new BigDecimal("0.94"), EnergyQualityStatus.VALID, Set.of());
        TransformerMonthlyBalance actual = calculator.calculate(input, singleMeterTopology(), policy(new BigDecimal("0.95")), UTC);
        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertDecimal("0.94", actual.coverageFraction());
        assertNull(actual.lossKwh());
        assertTrue(actual.qualityFlags().contains(QualityFlag.COVERAGE_INCOMPLETE));
    }

    @Test
    void missingMacroEnergyProducesIncompleteResult() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macroId = new MeterId("M-01");
        MeterId smartId = new MeterId("SM-01");
        TopologySnapshot topology = topology(circuit, transformer, macroId, List.of(smartId));
        TransformerBalanceInput input = input(transformer, circuit, JANUARY, List.of(smartId), Optional.empty(),
                List.of(energy(smartId, MeterKind.SMART_METER, "A-" + smartId.value(), transformer,
                        JANUARY, new BigDecimal("40"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));
        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);
        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.MISSING_MACRO));
        assertNull(actual.macroKwh());
    }

    @Test
    void invalidNegativeEnergyProducesInvalidResultWithoutTotals() {
        TransformerBalanceInput input = singleMeterInput(new BigDecimal("100"), new BigDecimal("-1"),
                BigDecimal.ONE, EnergyQualityStatus.INVALID, Set.of(QualityFlag.NEGATIVE_INPUT_ENERGY));
        TransformerMonthlyBalance actual = calculator.calculate(input, singleMeterTopology(), policy(BigDecimal.ONE), UTC);
        assertEquals(BalanceQualityStatus.INVALID, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.NEGATIVE_INPUT_ENERGY));
        assertNull(actual.lossKwh());
    }

    @Test
    void inconsistentAssociationIsReportedAsInvalidTopology() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macro = new MeterId("M-01");
        MeterId smart = new MeterId("SM-01");
        TopologySnapshot topology = topology(circuit, transformer, macro, List.of(smart));
        TransformerBalanceInput input = input(transformer, circuit, JANUARY, List.of(smart),
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        JANUARY, new BigDecimal("100"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart, MeterKind.SMART_METER, "association-not-in-topology", transformer,
                        JANUARY, new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));
        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);
        assertEquals(BalanceQualityStatus.INVALID, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.TOPOLOGY_ORPHAN));
        assertNull(actual.lossKwh());
    }

    @Test
    void associationOutsideTheReportingMonthIsATopologyConflict() {
        TransformerBalanceInput input = singleMeterInput(new BigDecimal("100"), new BigDecimal("80"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macro = new MeterId("M-01");
        MeterId smart = new MeterId("SM-01");
        Instant oldEnd = Instant.parse("2024-01-01T00:00:00Z");
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("old-topology"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)),
                List.of(new MacroMeter(macro)), List.of(SmartMeter.withUnknownProfile(smart)),
                List.of(
                        new TopologyAssociation(new AssociationId("A-M-01"), macro, MeterKind.TRANSFORMER_MACRO_METER,
                                transformer, ASSOCIATION_START, Optional.of(oldEnd)),
                        new TopologyAssociation(new AssociationId("A-SM-01"), smart, MeterKind.SMART_METER,
                                transformer, ASSOCIATION_START, Optional.of(oldEnd))));

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INVALID, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.TOPOLOGY_CONFLICT));
    }

    @Test
    void temporalMacroAssociationChangeWithinMonthIsIncompleteUntilEnergyIsSplit() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-SWAP");
        MeterId macro1 = new MeterId("M-01");
        MeterId macro2 = new MeterId("M-02");
        MeterId smart = new MeterId("SM-01");
        Instant midMonth = Instant.parse("2025-01-16T00:00:00Z");
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("swap-topology"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)),
                List.of(new MacroMeter(macro1), new MacroMeter(macro2)), List.of(SmartMeter.withUnknownProfile(smart)),
                List.of(
                        new TopologyAssociation(new AssociationId("A-M-01"), macro1, MeterKind.TRANSFORMER_MACRO_METER,
                                transformer, ASSOCIATION_START, Optional.of(midMonth)),
                        new TopologyAssociation(new AssociationId("A-M-02"), macro2, MeterKind.TRANSFORMER_MACRO_METER,
                                transformer, midMonth, Optional.empty()),
                        association("A-SM-01", smart, MeterKind.SMART_METER, transformer)));
        TransformerBalanceInput input = input(transformer, circuit, JANUARY, List.of(smart),
                Optional.of(energy(macro1, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        JANUARY, new BigDecimal("100"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart, MeterKind.SMART_METER, "A-SM-01", transformer,
                        JANUARY, new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);

        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.BOUNDARY_UNALLOCATED));
        assertNull(actual.lossKwh());
    }

    @Test
    void unknownCoverageCannotProduceACompleteBalance() {
        TransformerBalanceInput input = singleMeterInput(new BigDecimal("100"), null, null,
                EnergyQualityStatus.INCOMPLETE, Set.of(QualityFlag.COVERAGE_UNKNOWN));
        TransformerMonthlyBalance actual = calculator.calculate(input, singleMeterTopology(), policy(BigDecimal.ONE), UTC);
        assertEquals(BalanceQualityStatus.INCOMPLETE, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN));
        assertNull(actual.coverageFraction());
        assertNull(actual.lossKwh());
    }

    @Test
    void emptyPopulationRequiresEvidenceAndConfirmedPopulationIsDiagnosticOnly() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-EMPTY");
        MeterId macroId = new MeterId("M-EMPTY");
        TopologySnapshot topology = topology(circuit, transformer, macroId, List.of());
        TransformerBalanceInput input = input(transformer, circuit, JANUARY, List.of(),
                Optional.of(energy(macroId, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        JANUARY, new BigDecimal("1000"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())), List.of());

        TransformerMonthlyBalance unconfirmed = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC);
        TransformerMonthlyBalance confirmed = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC,
                SmartMeterPopulationEvidence.CONFIRMED_EMPTY);

        assertEquals(BalanceQualityStatus.INCOMPLETE, unconfirmed.qualityStatus());
        assertTrue(unconfirmed.qualityFlags().contains(QualityFlag.COVERAGE_UNKNOWN));
        assertEquals(BalanceQualityStatus.EMPTY_POPULATION, confirmed.qualityStatus());
        assertDecimal("0", confirmed.smartKwh());
        assertDecimal("1000", confirmed.lossKwh());
        assertDecimal("100", confirmed.lossPct());
        assertEquals(EnergyClassification.NOT_EVALUABLE, confirmed.classification());
    }

    @Test
    void confirmedEmptyPopulationWithZeroMacroHasNullPercentage() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-EMPTY-ZERO");
        MeterId macroId = new MeterId("M-EMPTY-ZERO");
        TopologySnapshot topology = topology(circuit, transformer, macroId, List.of());
        TransformerBalanceInput input = input(transformer, circuit, JANUARY, List.of(),
                Optional.of(energy(macroId, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        JANUARY, BigDecimal.ZERO, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())), List.of());

        TransformerMonthlyBalance actual = calculator.calculate(input, topology, policy(BigDecimal.ONE), UTC,
                SmartMeterPopulationEvidence.CONFIRMED_EMPTY);

        assertEquals(BalanceQualityStatus.EMPTY_POPULATION, actual.qualityStatus());
        assertDecimal("0", actual.lossKwh());
        assertNull(actual.lossPct());
        assertTrue(actual.qualityFlags().contains(QualityFlag.ZERO_MACRO_INPUT));
    }

    @Test
    void percentageUsesExplicitScaleAndRoundingOnlyForPresentation() {
        TransformerBalanceInput input = singleMeterInput(new BigDecimal("8"), new BigDecimal("7"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        R7Policy zeroScaleHalfEven = new R7Policy(new R7PolicyVersion("explicit-rounding-test"),
                BigDecimal.ONE, BigDecimal.ZERO, 1, 0, RoundingMode.HALF_EVEN);
        TransformerMonthlyBalance actual = calculator.calculate(input, singleMeterTopology(), zeroScaleHalfEven, UTC);
        assertDecimal("1", actual.lossKwh());
        assertDecimal("12", actual.lossPct());
    }

    @Test
    void concurrentIndependentCallsAreDeterministicAndShareNoMutableState() throws Exception {
        TransformerBalanceInput firstInput = singleMeterInput(new BigDecimal("100"), new BigDecimal("80"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TransformerBalanceInput secondInput = singleMeterInput(new BigDecimal("100"), new BigDecimal("80"),
                BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        TopologySnapshot firstTopology = singleMeterTopology();
        TopologySnapshot secondTopology = singleMeterTopology();
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<TransformerMonthlyBalance>> calls = List.of(
                    () -> calculator.calculate(firstInput, firstTopology, policy(BigDecimal.ONE), UTC),
                    () -> calculator.calculate(secondInput, secondTopology, policy(BigDecimal.ONE), UTC),
                    () -> calculator.calculate(firstInput, firstTopology, policy(BigDecimal.ONE), UTC),
                    () -> calculator.calculate(secondInput, secondTopology, policy(BigDecimal.ONE), UTC));
            List<Future<TransformerMonthlyBalance>> results = executor.invokeAll(calls);
            TransformerMonthlyBalance expected = results.getFirst().get();
            for (Future<TransformerMonthlyBalance> result : results) {
                assertEquals(expected, result.get());
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void mismatchedPeriodsAndNormalizationVersionsAreRejectedBeforeCalculation() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macro = new MeterId("M-01");
        MeterId smart = new MeterId("SM-01");
        MonthlyEnergy wrongMonth = energy(smart, MeterKind.SMART_METER, "A-" + smart.value(), transformer,
                JANUARY.plusMonths(1), new BigDecimal("80"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
        assertThrows(IllegalArgumentException.class, () -> input(transformer, circuit, JANUARY, List.of(smart),
                Optional.empty(), List.of(wrongMonth)));

        TransformerBalanceInput mixedVersions = input(transformer, circuit, JANUARY, List.of(smart),
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        JANUARY, new BigDecimal("100"), BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(new MonthlyEnergy(smart, MeterKind.SMART_METER, new NormalizationPolicyVersion("other"),
                        new AssociationId("A-" + smart.value()), transformer, JANUARY, new BigDecimal("80"),
                        BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(mixedVersions, singleMeterTopology(),
                policy(BigDecimal.ONE), UTC));
    }

    private static TransformerBalanceInput singleMeterInput(BigDecimal macroKwh, BigDecimal smartKwh,
                                                            BigDecimal coverage, EnergyQualityStatus smartStatus,
                                                            Set<QualityFlag> smartFlags) {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId macro = new MeterId("M-01");
        MeterId smart = new MeterId("SM-01");
        return input(transformer, circuit, JANUARY, List.of(smart),
                Optional.of(energy(macro, MeterKind.TRANSFORMER_MACRO_METER, "A-M-01", transformer,
                        JANUARY, macroKwh, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of())),
                List.of(energy(smart, MeterKind.SMART_METER, "A-" + smart.value(), transformer,
                        JANUARY, smartKwh, coverage, smartStatus, smartFlags)));
    }

    private static TransformerBalanceInput input(TransformerId transformer, CircuitId circuit, YearMonth month,
                                                 List<MeterId> expectedSmartIds, Optional<MonthlyEnergy> macro,
                                                 List<MonthlyEnergy> smartEnergies) {
        return new TransformerBalanceInput(transformer, circuit, month, expectedSmartIds, macro, smartEnergies);
    }

    private static MonthlyEnergy energy(MeterId id, MeterKind kind, String associationId,
                                        TransformerId transformer, YearMonth month, BigDecimal kwh,
                                        BigDecimal coverage, EnergyQualityStatus status, Set<QualityFlag> flags) {
        return new MonthlyEnergy(id, kind, NORMALIZATION, new AssociationId(associationId), transformer,
                month, kwh, coverage, status, flags);
    }

    private static TopologySnapshot singleMeterTopology() {
        return topology(new CircuitId("C-01"), new TransformerId("T-01"), new MeterId("M-01"),
                List.of(new MeterId("SM-01")));
    }

    private static TopologySnapshot topology(CircuitId circuit, TransformerId transformer, MeterId macro,
                                             List<MeterId> smartMeters) {
        List<SmartMeter> smartEntities = smartMeters.stream().map(SmartMeter::withUnknownProfile).toList();
        List<TopologyAssociation> associations = new ArrayList<>();
        associations.add(association("A-M-01", macro, MeterKind.TRANSFORMER_MACRO_METER, transformer));
        for (MeterId smart : smartMeters) {
            associations.add(association("A-" + smart.value(), smart, MeterKind.SMART_METER, transformer));
        }
        return new TopologySnapshot(new TopologyVersion("topology-test-1"), List.of(new Circuit(circuit)),
                List.of(new Transformer(transformer, circuit)), List.of(new MacroMeter(macro)),
                smartEntities, associations);
    }

    private static TopologyAssociation association(String id, MeterId meter, MeterKind kind, TransformerId transformer) {
        return new TopologyAssociation(new AssociationId(id), meter, kind, transformer,
                ASSOCIATION_START, Optional.empty());
    }

    private static R7Policy policy(BigDecimal minimumCoverage) {
        return new R7Policy(new R7PolicyVersion("policy-test-1"), minimumCoverage,
                BigDecimal.TEN, 3, 6, RoundingMode.HALF_EVEN);
    }

    private static Properties load(String filename) throws IOException {
        try (var stream = TransformerMonthlyBalanceCalculatorTest.class.getResourceAsStream("/fixtures/r7/" + filename)) {
            assertNotNull(stream, "missing fixture " + filename);
            Properties properties = new Properties();
            properties.load(stream);
            return properties;
        }
    }

    private static BigDecimal decimal(Properties fixture, String key) {
        return new BigDecimal(fixture.getProperty(key));
    }

    private static void assertDecimal(Properties fixture, String key, BigDecimal actual) {
        assertDecimal(fixture.getProperty(key), actual);
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but was " + actual);
    }
}
