package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MonthlyEnergyNormalizerTest {
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final DataVersion DATA = new DataVersion("synthetic-normalization-data-v1");
    private static final TopologyVersion TOPOLOGY_VERSION = new TopologyVersion("synthetic-topology-v1");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-policy-v0.1");
    private static final MeterId DEVICE = new MeterId("M-01");
    private static final TransformerId TRANSFORMER = new TransformerId("T-01");
    private static final CircuitId CIRCUIT = new CircuitId("C-01");
    private static final MonthlyEnergyNormalizer NORMALIZER = new MonthlyEnergyNormalizer();

    @Test
    void at12UsesCounterDifferencesAtExactMonthBoundaries() throws IOException {
        Properties oracle = load("at-12-13-monthly-normalization.properties");
        assertEquals("true", oracle.getProperty("synthetic"));
        YearMonth month = YearMonth.parse(oracle.getProperty("at12.month"));
        Instant start = start(month, UTC);
        Instant end = end(month, UTC);
        NormalizationResult actual = normalize(MeterKind.TRANSFORMER_MACRO_METER, month,
                fullTopology(DEVICE, MeterKind.TRANSFORMER_MACRO_METER, month, UTC),
                counterPolicy(), List.of(
                        reading(DEVICE, start, oracle.getProperty("at12.start_kwh"), "start", CounterReadingPhase.REGULAR,
                                CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, end, oracle.getProperty("at12.end_kwh"), "end", CounterReadingPhase.REGULAR,
                                CounterTransitionKind.CONTINUOUS, 0)), BigDecimal.ONE, UTC);

        MonthlyEnergy energy = onlyEnergy(actual);
        decimalEquals(oracle.getProperty("at12.expected_monthly_kwh"), energy.energyKwh());
        assertEquals(EnergyQualityStatus.VALID, energy.qualityStatus());
        decimalEquals("1", energy.coverageFraction());
        assertNotEquals(new BigDecimal(oracle.getProperty("at12.start_kwh")), energy.energyKwh(),
                "the cumulative register itself is not monthly consumption");
    }

    @Test
    void measuredZeroIsDistinctFromMissingAndMultipleMonthsUseBoundaryAnchors() {
        YearMonth january = YearMonth.of(2025, 1);
        TopologySnapshot topology = fullTopology(DEVICE, MeterKind.SMART_METER, january, UTC);
        NormalizationResult zero = normalize(MeterKind.SMART_METER, january, topology, counterPolicy(), List.of(
                reading(DEVICE, start(january, UTC), "55", "zero-start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, end(january, UTC), "55", "zero-end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.VALID, onlyEnergy(zero).qualityStatus());
        decimalEquals("0", onlyEnergy(zero).energyKwh());

        YearMonth december = YearMonth.of(2024, 12);
        List<CumulativeReading> threeBoundaries = List.of(
                reading(DEVICE, start(december, UTC), "100", "dec-start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, start(december.plusMonths(1), UTC), "120", "jan-start", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0),
                reading(DEVICE, start(december.plusMonths(2), UTC), "135", "feb-start", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0));
        NormalizationResult decemberResult = normalize(MeterKind.SMART_METER, december,
                fullTopology(DEVICE, MeterKind.SMART_METER, december, UTC), counterPolicy(), threeBoundaries,
                BigDecimal.ONE, UTC);
        NormalizationResult januaryResult = normalize(MeterKind.SMART_METER, december.plusMonths(1),
                fullTopology(DEVICE, MeterKind.SMART_METER, december.plusMonths(1), UTC), counterPolicy(), threeBoundaries,
                BigDecimal.ONE, UTC);
        decimalEquals("20", onlyEnergy(decemberResult).energyKwh());
        decimalEquals("15", onlyEnergy(januaryResult).energyKwh());
    }

    @Test
    void leapFebruaryUsesZoneBoundariesAndKeepsCoverageExact() {
        YearMonth leapFebruary = YearMonth.of(2024, 2);
        ZoneId newYork = ZoneId.of("America/New_York");
        List<CumulativeReading> readings = List.of(
                reading(DEVICE, start(leapFebruary, newYork), "10", "leap-start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, end(leapFebruary, newYork), "39.25", "leap-end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0));
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, leapFebruary,
                fullTopology(DEVICE, MeterKind.SMART_METER, leapFebruary, newYork), counterPolicy(), readings,
                BigDecimal.ONE, newYork));

        decimalEquals("29.25", actual.energyKwh());
        decimalEquals("1", actual.coverageFraction());
        assertEquals(EnergyQualityStatus.VALID, actual.qualityStatus());
    }

    @Test
    void springForwardAndFallBackUseActualElapsedHoursForMonthlyEnergyAndCoverage() {
        ZoneId newYork = ZoneId.of("America/New_York");
        assertDstMonth(newYork, YearMonth.of(2024, 3), 743L);
        assertDstMonth(newYork, YearMonth.of(2024, 11), 721L);
    }

    private void assertDstMonth(ZoneId zone, YearMonth month, long expectedHours) {
        Instant monthStart = start(month, zone);
        Instant monthEnd = end(month, zone);
        assertEquals(expectedHours, Duration.between(monthStart, monthEnd).toHours());
        MonthlyEnergy energy = onlyEnergy(normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, zone), counterPolicy(), List.of(
                        reading(DEVICE, monthStart, "0", "dst-start-" + month,
                                CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, monthEnd, Long.toString(expectedHours), "dst-end-" + month,
                                CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, zone));

        decimalEquals(Long.toString(expectedHours), energy.energyKwh());
        decimalEquals("1", energy.coverageFraction());
        assertEquals(EnergyQualityStatus.VALID, energy.qualityStatus());
    }

    @Test
    void outOfOrderAndIdenticalDuplicatesAreDeterministicAndDoNotDoubleCount() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant end = end(month, UTC);
        CumulativeReading atStart = reading(DEVICE, start, "100", "s1", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0);
        CumulativeReading duplicateAtStart = reading(DEVICE, start, "100.0", "s1-copy", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0);
        CumulativeReading atEnd = reading(DEVICE, end, "220", "s2", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0);
        List<CumulativeReading> reversed = List.of(atEnd, duplicateAtStart, atStart);
        NormalizationResult result1 = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), reversed, BigDecimal.ONE, UTC);
        NormalizationResult result2 = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), reversed, BigDecimal.ONE, UTC);

        assertEquals(result1, result2);
        assertEquals(1, result1.duplicateCount());
        decimalEquals("120", onlyEnergy(result1).energyKwh());
        assertTrue(onlyEnergy(result1).qualityFlags().contains(QualityFlag.IDENTICAL_DUPLICATE_IGNORED));
        assertTrue(onlyEnergy(result1).qualityFlags().contains(QualityFlag.INPUT_REORDERED));
    }

    @Test
    void missingBoundaryAndUnexplainedCounterDecreaseRemainUnevaluable() throws IOException {
        Properties oracle = load("at-12-13-monthly-normalization.properties");
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant middle = start.plusSeconds(15L * 24 * 60 * 60);
        NormalizationResult missingBoundary = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), List.of(
                        reading(DEVICE, start, "100", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, middle, "120", "middle", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.valueOf(oracle.getProperty("at13.missing_boundary_status")), onlyEnergy(missingBoundary).qualityStatus());
        assertNull(onlyEnergy(missingBoundary).energyKwh());
        assertTrue(onlyEnergy(missingBoundary).qualityFlags().contains(QualityFlag.COVERAGE_INCOMPLETE));

        NormalizationResult decrease = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), List.of(
                        reading(DEVICE, start, "100", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, middle, "120", "middle", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0),
                        reading(DEVICE, end(month, UTC), "10", "decreased", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.valueOf(oracle.getProperty("at13.unknown_decrease_status")), onlyEnergy(decrease).qualityStatus());
        assertTrue(onlyEnergy(decrease).qualityFlags().contains(QualityFlag.COUNTER_DECREASE_UNEXPLAINED));
        assertTrue(decrease.rejectedObservations().stream().anyMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.UNEXPLAINED_COUNTER_DECREASE));
        assertNull(onlyEnergy(decrease).energyKwh());
    }

    @Test
    void knownResetCanBeSegmentedButDoesNotInventResetIntervalEnergy() throws IOException {
        Properties oracle = load("at-12-13-monthly-normalization.properties");
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant resetAt = start.plusSeconds(15L * 24 * 60 * 60);
        Instant end = end(month, UTC);
        List<CumulativeReading> readings = List.of(
                reading(DEVICE, start, "100", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, resetAt, oracle.getProperty("at13.reset_known_before_kwh"), "pre-reset",
                        CounterReadingPhase.BEFORE_RESET, CounterTransitionKind.CONTINUOUS, 0),
                reading(DEVICE, resetAt, "0", "post-reset", CounterReadingPhase.AFTER_RESET, CounterTransitionKind.RESET, 0),
                reading(DEVICE, end, oracle.getProperty("at13.reset_known_after_kwh"), "end",
                        CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0));
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), readings,
                BigDecimal.ONE, UTC));

        decimalEquals(oracle.getProperty("at13.reset_known_expected_kwh"), actual.energyKwh());
        assertEquals(EnergyQualityStatus.VALID, actual.qualityStatus());
        assertTrue(actual.qualityFlags().contains(QualityFlag.COUNTER_RESET_SEGMENTED));
        assertFalse(actual.qualityFlags().contains(QualityFlag.COUNTER_RESET_UNRESOLVED));
    }

    @Test
    void explicitRolloverRequiresKnownModulusAndProducesOnlyCounterDelta() {
        YearMonth month = YearMonth.of(2025, 1);
        EnergyNormalizationPolicy rolloverPolicy = new EnergyNormalizationPolicy(NORMALIZATION,
                NormalizationStrategy.CUMULATIVE_COUNTER, EnergySourceUnit.KILOWATT_HOUR,
                Optional.of(new CounterRolloverPolicy(new BigDecimal("1000"), 1)), Optional.empty());
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), rolloverPolicy, List.of(
                        reading(DEVICE, start(month, UTC), "990", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, end(month, UTC), "20", "rollover", CounterReadingPhase.REGULAR, CounterTransitionKind.ROLLOVER, 1)),
                BigDecimal.ONE, UTC));
        decimalEquals("30", actual.energyKwh());
        assertTrue(actual.qualityFlags().contains(QualityFlag.COUNTER_ROLLOVER_APPLIED));

        NormalizationResult unknownModulus = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), List.of(
                        reading(DEVICE, start(month, UTC), "990", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, end(month, UTC), "20", "rollover-unconfigured", CounterReadingPhase.REGULAR, CounterTransitionKind.ROLLOVER, 1)),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.INVALID, onlyEnergy(unknownModulus).qualityStatus());
        assertTrue(onlyEnergy(unknownModulus).qualityFlags().contains(QualityFlag.SOURCE_SEMANTICS_UNRESOLVED));
    }

    @Test
    void contradictoryDuplicatesAreInvalidAndBoundaryCrossingIntervalsAreNotSplit() throws IOException {
        Properties oracle = load("at-12-13-monthly-normalization.properties");
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant end = end(month, UTC);
        NormalizationResult conflict = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), List.of(
                        reading(DEVICE, start, "100", "a", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, start, "101", "b", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, end, "220", "z", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.valueOf(oracle.getProperty("at13.conflicting_duplicate_status")), onlyEnergy(conflict).qualityStatus());
        assertTrue(onlyEnergy(conflict).qualityFlags().contains(QualityFlag.DUPLICATE_CONFLICT));
        assertNull(onlyEnergy(conflict).energyKwh());

        NormalizationResult sourceIdConflict = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), counterPolicy(), List.of(
                        reading(DEVICE, start, "100", "reused-id", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                        reading(DEVICE, start.plusSeconds(100), "101", "reused-id", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0),
                        reading(DEVICE, end, "220", "z", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertTrue(sourceIdConflict.rejectedObservations().stream().anyMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.SOURCE_ID_CONFLICT));
        assertEquals(EnergyQualityStatus.INVALID, onlyEnergy(sourceIdConflict).qualityStatus());

        Instant middle = start.plusSeconds(15L * 24 * 60 * 60);
        IntervalEnergy crosses = new IntervalEnergy(DEVICE, middle, end.plusSeconds(1), new BigDecimal("10"),
                EnergySourceUnit.KILOWATT_HOUR, "crossing-month");
        NormalizationResult boundary = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), intervalPolicy(), List.of(crosses), BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.INCOMPLETE, onlyEnergy(boundary).qualityStatus());
        assertTrue(onlyEnergy(boundary).qualityFlags().contains(QualityFlag.BOUNDARY_UNALLOCATED));
        assertTrue(boundary.rejectedObservations().stream().anyMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.INTERVAL_CROSSES_MONTH));
        assertNull(onlyEnergy(boundary).energyKwh());
    }

    @Test
    void intervalDuplicatesDeduplicateAndPartialOverlapIsInvalid() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant end = end(month, UTC);
        IntervalEnergy first = new IntervalEnergy(DEVICE, start, end, new BigDecimal("120.00"),
                EnergySourceUnit.KILOWATT_HOUR, "interval-1");
        IntervalEnergy duplicate = new IntervalEnergy(DEVICE, start, end, new BigDecimal("120"),
                EnergySourceUnit.KILOWATT_HOUR, "interval-2");
        NormalizationResult deduped = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), intervalPolicy(), List.of(first, duplicate),
                BigDecimal.ONE, UTC);
        decimalEquals("120", onlyEnergy(deduped).energyKwh());
        assertEquals(1, deduped.duplicateCount());

        IntervalEnergy left = new IntervalEnergy(DEVICE, start, start.plusSeconds(100), new BigDecimal("2"),
                EnergySourceUnit.KILOWATT_HOUR, "left");
        IntervalEnergy right = new IntervalEnergy(DEVICE, start.plusSeconds(50), end, new BigDecimal("3"),
                EnergySourceUnit.KILOWATT_HOUR, "right");
        NormalizationResult overlap = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), intervalPolicy(), List.of(left, right),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.INVALID, onlyEnergy(overlap).qualityStatus());
        assertTrue(onlyEnergy(overlap).qualityFlags().contains(QualityFlag.INTERVAL_OVERLAP));
    }

    @Test
    void explicitAveragePowerIntervalConvertsThirtyMinutesToOneKwh() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant halfHour = start.plusSeconds(1800);
        TopologySnapshot topology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, halfHour);
        PowerInterval interval = new PowerInterval(DEVICE, start, halfHour, new BigDecimal("2"),
                EnergySourceUnit.KILOWATT, "p-interval");
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month, topology,
                powerIntervalPolicy(), List.of(interval), BigDecimal.ONE, UTC));
        decimalEquals("1", actual.energyKwh());
        decimalEquals("1", actual.coverageFraction());
        assertEquals(EnergyQualityStatus.VALID, actual.qualityStatus());
    }

    @Test
    void nonTerminatingPowerIntegrationUsesDeclaredDecimal128Precision() throws IOException {
        Properties oracle = load("at-12-13-monthly-normalization.properties");
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant twentyMinutes = start.plusSeconds(1200);
        TopologySnapshot topology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, twentyMinutes);
        PowerInterval interval = new PowerInterval(DEVICE, start, twentyMinutes, BigDecimal.ONE,
                EnergySourceUnit.KILOWATT, "one-kw-twenty-minutes");
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month, topology,
                powerIntervalPolicy(), List.of(interval), BigDecimal.ONE, UTC));
        decimalEquals(oracle.getProperty("power.one_kw_twenty_minutes_expected_kwh"), actual.energyKwh());
        assertEquals(EnergyQualityStatus.VALID, actual.qualityStatus());
    }

    @Test
    void explicitPowerSampleIntegrationAndUnitConversionAreExactForDeclaredPartition() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant halfHour = start.plusSeconds(1800);
        TopologySnapshot topology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, halfHour);
        EnergyNormalizationPolicy samplePolicy = new EnergyNormalizationPolicy(NORMALIZATION,
                NormalizationStrategy.POWER_SAMPLES, EnergySourceUnit.WATT,
                Optional.empty(), Optional.of(new PowerSamplingPolicy(PowerIntegrationMethod.LINEAR_INTERPOLATION,
                java.time.Duration.ofMinutes(30))));
        List<PowerSample> samples = List.of(
                new PowerSample(DEVICE, start, new BigDecimal("1000"), EnergySourceUnit.WATT, "p0"),
                new PowerSample(DEVICE, halfHour, new BigDecimal("3000"), EnergySourceUnit.WATT, "p1"));
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month, topology, samplePolicy,
                samples, BigDecimal.ONE, UTC));
        decimalEquals("1", actual.energyKwh());
        assertEquals(EnergyQualityStatus.VALID, actual.qualityStatus());
    }

    @Test
    void negativePowerSamplesAreRejectedByTheirOwnRecordBeforePairIntegration() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant halfHour = start.plusSeconds(1800);
        Instant hour = start.plusSeconds(3600);
        TopologySnapshot topology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, hour);
        EnergyNormalizationPolicy sampling = new EnergyNormalizationPolicy(NORMALIZATION,
                NormalizationStrategy.POWER_SAMPLES, EnergySourceUnit.KILOWATT,
                Optional.empty(), Optional.of(new PowerSamplingPolicy(PowerIntegrationMethod.LEFT_HOLD,
                java.time.Duration.ofMinutes(30))));

        assertInvalidPowerSamples(topology, month, sampling, List.of(
                new PowerSample(DEVICE, start, new BigDecimal("-2"), EnergySourceUnit.KILOWATT, "single-negative")),
                Set.of("single-negative"));
        assertInvalidPowerSamples(topology, month, sampling, List.of(
                new PowerSample(DEVICE, start, new BigDecimal("-2"), EnergySourceUnit.KILOWATT, "left-negative"),
                new PowerSample(DEVICE, halfHour, new BigDecimal("3"), EnergySourceUnit.KILOWATT, "right-valid")),
                Set.of("left-negative"));
        assertInvalidPowerSamples(topology, month, sampling, List.of(
                new PowerSample(DEVICE, start, new BigDecimal("2"), EnergySourceUnit.KILOWATT, "left-valid"),
                new PowerSample(DEVICE, halfHour, new BigDecimal("-3"), EnergySourceUnit.KILOWATT, "right-negative")),
                Set.of("right-negative"));
        assertInvalidPowerSamples(topology, month, sampling, List.of(
                new PowerSample(DEVICE, start, new BigDecimal("-2"), EnergySourceUnit.KILOWATT, "negative-1"),
                new PowerSample(DEVICE, halfHour, new BigDecimal("-3"), EnergySourceUnit.KILOWATT, "negative-2"),
                new PowerSample(DEVICE, hour, new BigDecimal("4"), EnergySourceUnit.KILOWATT, "valid-3")),
                Set.of("negative-1", "negative-2"));
    }

    @Test
    void leftHoldPowerSamplesUseOnlyTheExplicitPrecedingSample() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant halfHour = start.plusSeconds(1800);
        TopologySnapshot topology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, halfHour);
        EnergyNormalizationPolicy samplePolicy = new EnergyNormalizationPolicy(NORMALIZATION,
                NormalizationStrategy.POWER_SAMPLES, EnergySourceUnit.KILOWATT,
                Optional.empty(), Optional.of(new PowerSamplingPolicy(PowerIntegrationMethod.LEFT_HOLD,
                java.time.Duration.ofMinutes(30))));
        List<PowerSample> samples = List.of(
                new PowerSample(DEVICE, start, new BigDecimal("2"), EnergySourceUnit.KILOWATT, "left"),
                new PowerSample(DEVICE, halfHour, new BigDecimal("99"), EnergySourceUnit.KILOWATT, "right"));
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month, topology,
                samplePolicy, samples, BigDecimal.ONE, UTC));
        decimalEquals("1", actual.energyKwh());
        assertEquals(EnergyQualityStatus.VALID, actual.qualityStatus());
    }

    @Test
    void monthlyAggregateRequiresCompletenessAndNormalizesWhWithoutGuessing() {
        YearMonth month = YearMonth.of(2025, 1);
        MonthlyAggregate aggregate = new MonthlyAggregate(DEVICE, month, new BigDecimal("120000"),
                EnergySourceUnit.WATT_HOUR, "aggregate", true);
        MonthlyEnergy actual = onlyEnergy(normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), aggregatePolicy(EnergySourceUnit.WATT_HOUR),
                List.of(aggregate), BigDecimal.ONE, UTC));
        decimalEquals("120", actual.energyKwh());

        MonthlyAggregate incomplete = new MonthlyAggregate(DEVICE, month, new BigDecimal("120000"),
                EnergySourceUnit.WATT_HOUR, "aggregate-incomplete", false);
        NormalizationResult notComplete = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), aggregatePolicy(EnergySourceUnit.WATT_HOUR),
                List.of(incomplete), BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.INCOMPLETE, onlyEnergy(notComplete).qualityStatus());
        assertNull(onlyEnergy(notComplete).energyKwh());
        assertTrue(notComplete.rejectedObservations().stream().anyMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.INCOMPLETE_MONTHLY_AGGREGATE));
    }

    @Test
    void incompatibleUnitsAndMixedDevicePartitionsAreRejectedExplicitly() {
        YearMonth month = YearMonth.of(2025, 1);
        IntervalEnergy wrongUnit = new IntervalEnergy(DEVICE, start(month, UTC), end(month, UTC),
                new BigDecimal("120"), EnergySourceUnit.WATT_HOUR, "wrong-unit");
        NormalizationResult unitMismatch = normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), intervalPolicy(), List.of(wrongUnit),
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.INVALID, onlyEnergy(unitMismatch).qualityStatus());
        assertTrue(onlyEnergy(unitMismatch).qualityFlags().contains(QualityFlag.UNIT_UNRESOLVED));
        assertTrue(unitMismatch.rejectedObservations().stream().anyMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.UNIT_MISMATCH));

        MeterId other = new MeterId("M-OTHER");
        CumulativeReading first = reading(DEVICE, start(month, UTC), "0", "m1", CounterReadingPhase.REGULAR,
                CounterTransitionKind.FIRST, 0);
        CumulativeReading second = reading(other, end(month, UTC), "1", "m2", CounterReadingPhase.REGULAR,
                CounterTransitionKind.CONTINUOUS, 0);
        assertThrows(IllegalArgumentException.class, () -> new NormalizationRequest(DATA, DEVICE,
                MeterKind.SMART_METER, month, UTC, fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC),
                policy("15", 2), counterPolicy(), List.of(first, second)));
    }

    @Test
    void sampleGapBeyondTheDeclaredPolicyDoesNotGetInterpolated() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant halfHour = start.plusSeconds(1800);
        Instant hour = start.plusSeconds(3600);
        TopologySnapshot topology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, hour);
        EnergyNormalizationPolicy policy = new EnergyNormalizationPolicy(NORMALIZATION,
                NormalizationStrategy.POWER_SAMPLES, EnergySourceUnit.KILOWATT,
                Optional.empty(), Optional.of(new PowerSamplingPolicy(PowerIntegrationMethod.LEFT_HOLD,
                java.time.Duration.ofMinutes(30))));
        List<PowerSample> samples = List.of(
                new PowerSample(DEVICE, start, new BigDecimal("2"), EnergySourceUnit.KILOWATT, "p0"),
                new PowerSample(DEVICE, hour, new BigDecimal("2"), EnergySourceUnit.KILOWATT, "p1"));
        NormalizationResult result = normalize(MeterKind.SMART_METER, month, topology, policy, samples,
                BigDecimal.ONE, UTC);
        assertEquals(EnergyQualityStatus.INCOMPLETE, onlyEnergy(result).qualityStatus());
        assertNull(onlyEnergy(result).energyKwh());
        assertTrue(result.rejectedObservations().stream().anyMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.SAMPLE_GAP_EXCEEDS_POLICY));
    }

    @Test
    void devicesHaveIndependentResultsAndConcurrentCallsDoNotShareState() throws Exception {
        YearMonth month = YearMonth.of(2025, 1);
        MeterId deviceA = new MeterId("M-A");
        MeterId deviceB = new MeterId("M-B");
        TopologySnapshot topologyA = fullTopology(deviceA, MeterKind.SMART_METER, month, UTC);
        TopologySnapshot topologyB = oneAssociation(deviceB, MeterKind.SMART_METER, "A-B", TRANSFORMER,
                CIRCUIT, start(month, UTC).minusSeconds(3600), end(month, UTC).plusSeconds(3600));
        NormalizationRequest requestA = requestFor(deviceA, month, topologyA, List.of(
                reading(deviceA, start(month, UTC), "10", "a-start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(deviceA, end(month, UTC), "15", "a-end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)));
        NormalizationRequest requestB = requestFor(deviceB, month, topologyB, List.of(
                reading(deviceB, start(month, UTC), "100", "b-start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(deviceB, end(month, UTC), "125", "b-end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> NORMALIZER.normalize(requestA));
            var b = executor.submit(() -> NORMALIZER.normalize(requestB));
            decimalEquals("5", onlyEnergy(a.get()).energyKwh());
            decimalEquals("25", onlyEnergy(b.get()).energyKwh());
            assertEquals("M-A", onlyEnergy(NORMALIZER.normalize(requestA)).deviceId().value());
            assertEquals("M-B", onlyEnergy(NORMALIZER.normalize(requestB)).deviceId().value());
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void negativeEnergyAndUnknownNegativePowerAreInvalid() {
        YearMonth month = YearMonth.of(2025, 1);
        IntervalEnergy negativeEnergy = new IntervalEnergy(DEVICE, start(month, UTC), end(month, UTC),
                new BigDecimal("-1"), EnergySourceUnit.KILOWATT_HOUR, "negative-energy");
        MonthlyEnergy invalidEnergy = onlyEnergy(normalize(MeterKind.SMART_METER, month,
                fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC), intervalPolicy(), List.of(negativeEnergy),
                BigDecimal.ONE, UTC));
        assertEquals(EnergyQualityStatus.INVALID, invalidEnergy.qualityStatus());
        assertTrue(invalidEnergy.qualityFlags().contains(QualityFlag.NEGATIVE_INPUT_ENERGY));
        assertNull(invalidEnergy.energyKwh());

        Instant start = start(month, UTC);
        Instant halfHour = start.plusSeconds(1800);
        TopologySnapshot partialTopology = oneAssociation(DEVICE, MeterKind.SMART_METER, "A-01", TRANSFORMER,
                CIRCUIT, start, halfHour);
        PowerInterval negativePower = new PowerInterval(DEVICE, start, halfHour, new BigDecimal("-2"),
                EnergySourceUnit.KILOWATT, "negative-power");
        MonthlyEnergy invalidPower = onlyEnergy(normalize(MeterKind.SMART_METER, month, partialTopology,
                powerIntervalPolicy(), List.of(negativePower), BigDecimal.ONE, UTC));
        assertEquals(EnergyQualityStatus.INVALID, invalidPower.qualityStatus());
        assertTrue(invalidPower.qualityFlags().contains(QualityFlag.UNKNOWN_POWER_SIGN));
    }

    @Test
    void topologyChangeAllocatesOnlyIntervalsWithReadingsAtTheAssociationBoundary() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant middle = start.plusSeconds(15L * 24 * 60 * 60);
        Instant end = end(month, UTC);
        TopologySnapshot topology = topologyWithAssociations(DEVICE, MeterKind.SMART_METER, List.of(
                new AssociationSpec("A-OLD", "T-OLD", "C-OLD", start, middle),
                new AssociationSpec("A-NEW", "T-NEW", "C-NEW", middle, end)));
        NormalizationResult result = normalize(MeterKind.SMART_METER, month, topology, counterPolicy(), List.of(
                reading(DEVICE, start, "100", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, middle, "120", "association-boundary", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0),
                reading(DEVICE, end, "150", "end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertEquals(2, result.monthlyEnergies().size());
        assertEquals(EnergyQualityStatus.VALID, result.monthlyEnergies().get(0).qualityStatus());
        assertEquals(EnergyQualityStatus.VALID, result.monthlyEnergies().get(1).qualityStatus());
        decimalEquals("20", result.monthlyEnergies().stream().filter(row -> row.topologyAssociationId().value().equals("A-OLD"))
                .findFirst().orElseThrow().energyKwh());
        decimalEquals("30", result.monthlyEnergies().stream().filter(row -> row.topologyAssociationId().value().equals("A-NEW"))
                .findFirst().orElseThrow().energyKwh());
    }

    @Test
    void unalignedTopologyChangeDoesNotAllocateCounterDeltaProportionally() {
        YearMonth month = YearMonth.of(2025, 1);
        Instant start = start(month, UTC);
        Instant middle = start.plusSeconds(15L * 24 * 60 * 60);
        Instant end = end(month, UTC);
        Instant observed = middle.plusSeconds(3600);
        TopologySnapshot topology = topologyWithAssociations(DEVICE, MeterKind.SMART_METER, List.of(
                new AssociationSpec("A-OLD", "T-OLD", "C-OLD", start, middle),
                new AssociationSpec("A-NEW", "T-NEW", "C-NEW", middle, end)));
        NormalizationResult result = normalize(MeterKind.SMART_METER, month, topology, counterPolicy(), List.of(
                reading(DEVICE, start, "100", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, observed, "120", "after-change", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0),
                reading(DEVICE, end, "150", "end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        assertTrue(result.monthlyEnergies().stream().allMatch(row -> row.qualityStatus() == EnergyQualityStatus.INCOMPLETE));
        assertTrue(result.monthlyEnergies().stream().allMatch(row -> row.qualityFlags().contains(QualityFlag.BOUNDARY_UNALLOCATED)));
        assertTrue(result.monthlyEnergies().stream().allMatch(row -> row.energyKwh() == null));
    }

    @Test
    void independentDevicePartitionsAreThreadSafeAndRepeatable() throws Exception {
        YearMonth month = YearMonth.of(2025, 1);
        TopologySnapshot topology = fullTopology(DEVICE, MeterKind.SMART_METER, month, UTC);
        NormalizationRequest request = request(MeterKind.SMART_METER, month, topology, counterPolicy(), List.of(
                reading(DEVICE, start(month, UTC), "1.25", "start", CounterReadingPhase.REGULAR, CounterTransitionKind.FIRST, 0),
                reading(DEVICE, end(month, UTC), "2.50", "end", CounterReadingPhase.REGULAR, CounterTransitionKind.CONTINUOUS, 0)),
                BigDecimal.ONE, UTC);
        NormalizationResult expected = NORMALIZER.normalize(request);
        var executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<NormalizationResult>> tasks = new ArrayList<>();
            for (int i = 0; i < 12; i++) tasks.add(() -> NORMALIZER.normalize(request));
            for (var future : executor.invokeAll(tasks)) assertEquals(expected, future.get());
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
        decimalEquals("1.25", onlyEnergy(expected).energyKwh());
    }

    @Test
    void normalizerOutputFlowsThroughT05T06AndT07WithoutDuplicatingTheirAlgorithms() throws IOException {
        Properties oracle = load("r7-normalization-end-to-end.properties");
        assertEquals("true", oracle.getProperty("synthetic"));
        YearMonth month = YearMonth.parse(oracle.getProperty("month"));
        MeterId macroId = new MeterId("M-MACRO");
        MeterId smartId = new MeterId("M-SMART");
        TopologySnapshot topology = fullTwoMeterTopology(macroId, smartId, month);
        EnergyNormalizationPolicy aggregatePolicy = aggregatePolicy(EnergySourceUnit.KILOWATT_HOUR);
        NormalizationResult macroPartition = normalize(MeterKind.TRANSFORMER_MACRO_METER, month, topology,
                aggregatePolicy, List.of(new MonthlyAggregate(macroId, month,
                        new BigDecimal(oracle.getProperty("macro_kwh")), EnergySourceUnit.KILOWATT_HOUR,
                        "macro-aggregate", true)), BigDecimal.ONE, UTC);
        NormalizationResult smartPartition = normalize(MeterKind.SMART_METER, month, topology,
                aggregatePolicy, List.of(new MonthlyAggregate(smartId, month,
                        new BigDecimal(oracle.getProperty("smart_kwh")), EnergySourceUnit.KILOWATT_HOUR,
                        "smart-aggregate", true)), BigDecimal.ONE, UTC);
        MonthlyEnergy macro = onlyEnergy(macroPartition);
        MonthlyEnergy smart = onlyEnergy(smartPartition);
        R7Policy r7Policy = policy(oracle.getProperty("classification_threshold_pct"),
                Integer.parseInt(oracle.getProperty("classification_consecutive_months")));
        TransformerBalanceInput transformerInput = new TransformerBalanceInput(TRANSFORMER, CIRCUIT, month,
                List.of(smartId), Optional.of(macro), List.of(smart));
        R7Request request = R7Request.fromNormalizationResults(DATA, TOPOLOGY_VERSION, NORMALIZATION,
                month, month, UTC, topology, List.of(macroPartition, smartPartition), r7Policy);
        assertTrue(macroPartition.hasVerifiedProvenance());
        assertTrue(request.hasVerifiedNormalizationProvenance());

        TransformerMonthlyBalance transformer = new TransformerMonthlyBalanceCalculator()
                .calculate(transformerInput, topology, r7Policy, UTC);
        CircuitMonthlyBalance circuit = new CircuitMonthlyBalanceCalculator().calculate(
                new CircuitBalanceInput(CIRCUIT, month, List.of(TRANSFORMER), List.of(transformerInput)), request);
        R7Result raw = new R7Result(DATA, TOPOLOGY_VERSION, NORMALIZATION, r7Policy.policyVersion(), UTC,
                month, month, List.of(transformer), List.of(circuit));
        R7Result classified = new EnergyClassificationService().classify(raw, request);

        decimalEquals(oracle.getProperty("expected_loss_kwh"), transformer.lossKwh());
        decimalEquals(oracle.getProperty("expected_loss_pct"), transformer.lossPct());
        decimalEquals(oracle.getProperty("expected_loss_kwh"), circuit.lossKwh());
        assertEquals(EnergyClassification.valueOf(oracle.getProperty("expected_classification")),
                classified.transformerBalances().getFirst().classification());
        assertEquals(EnergyClassification.valueOf(oracle.getProperty("expected_classification")),
                classified.circuitBalances().getFirst().classification());
    }

    private static NormalizationResult normalize(MeterKind kind, YearMonth month, TopologySnapshot topology,
                                                 EnergyNormalizationPolicy sourcePolicy,
                                                 List<? extends EnergyObservation> observations,
                                                 BigDecimal minimumCoverage, ZoneId zone) {
        return NORMALIZER.normalize(request(kind, month, topology, sourcePolicy, observations, minimumCoverage, zone));
    }

    private static NormalizationRequest request(MeterKind kind, YearMonth month, TopologySnapshot topology,
                                               EnergyNormalizationPolicy sourcePolicy,
                                               List<? extends EnergyObservation> observations,
                                               BigDecimal minimumCoverage, ZoneId zone) {
        List<EnergyObservation> copy = observations.stream().map(item -> (EnergyObservation) item).toList();
        MeterId device = copy.isEmpty() ? DEVICE : copy.getFirst().deviceId();
        return new NormalizationRequest(DATA, device, kind, month, zone, topology,
                policy("15", 2, minimumCoverage), sourcePolicy, copy);
    }

    private static NormalizationRequest requestFor(MeterId device, YearMonth month, TopologySnapshot topology,
                                                   List<CumulativeReading> readings) {
        return new NormalizationRequest(DATA, device, MeterKind.SMART_METER, month, UTC, topology,
                policy("15", 2), counterPolicy(), new ArrayList<>(readings));
    }

    private static EnergyNormalizationPolicy counterPolicy() {
        return new EnergyNormalizationPolicy(NORMALIZATION, NormalizationStrategy.CUMULATIVE_COUNTER,
                EnergySourceUnit.KILOWATT_HOUR, Optional.empty(), Optional.empty());
    }

    private static EnergyNormalizationPolicy intervalPolicy() {
        return new EnergyNormalizationPolicy(NORMALIZATION, NormalizationStrategy.INTERVAL_ENERGY,
                EnergySourceUnit.KILOWATT_HOUR, Optional.empty(), Optional.empty());
    }

    private static EnergyNormalizationPolicy powerIntervalPolicy() {
        return new EnergyNormalizationPolicy(NORMALIZATION, NormalizationStrategy.POWER_INTERVAL,
                EnergySourceUnit.KILOWATT, Optional.empty(), Optional.empty());
    }

    private static EnergyNormalizationPolicy aggregatePolicy(EnergySourceUnit unit) {
        return new EnergyNormalizationPolicy(NORMALIZATION, NormalizationStrategy.MONTHLY_AGGREGATE,
                unit, Optional.empty(), Optional.empty());
    }

    private static R7Policy policy(String threshold, int consecutive) {
        return policy(threshold, consecutive, BigDecimal.ONE);
    }

    private static R7Policy policy(String threshold, int consecutive, BigDecimal minimumCoverage) {
        return new R7Policy(new R7PolicyVersion("synthetic-policy-v1"), minimumCoverage,
                new BigDecimal(threshold), consecutive, 2, RoundingMode.HALF_UP);
    }

    private static CumulativeReading reading(MeterId device, Instant at, String value, String id,
                                             CounterReadingPhase phase, CounterTransitionKind transition,
                                             int rollovers) {
        return new CumulativeReading(device, at, new BigDecimal(value), EnergySourceUnit.KILOWATT_HOUR,
                id, phase, transition, rollovers);
    }

    private static MonthlyEnergy onlyEnergy(NormalizationResult result) {
        assertEquals(1, result.monthlyEnergies().size());
        return result.monthlyEnergies().getFirst();
    }

    private static void assertInvalidPowerSamples(TopologySnapshot topology, YearMonth month,
                                                  EnergyNormalizationPolicy sampling,
                                                  List<PowerSample> samples, Set<String> negativeRecordIds) {
        NormalizationResult result = normalize(MeterKind.SMART_METER, month, topology, sampling,
                samples, BigDecimal.ONE, UTC);
        MonthlyEnergy energy = onlyEnergy(result);
        assertEquals(EnergyQualityStatus.INVALID, energy.qualityStatus());
        assertNull(energy.energyKwh());
        assertTrue(energy.qualityFlags().contains(QualityFlag.UNKNOWN_POWER_SIGN));
        assertEquals(negativeRecordIds, result.rejectedObservations().stream()
                .filter(rejection -> rejection.reason() == NormalizationRejectionReason.UNKNOWN_POWER_SIGN)
                .map(rejection -> rejection.observation().sourceRecordId())
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(negativeRecordIds.size(), result.rejectedObservations().stream()
                .filter(rejection -> rejection.reason() == NormalizationRejectionReason.UNKNOWN_POWER_SIGN)
                .count());
    }

    private static TopologySnapshot fullTopology(MeterId device, MeterKind kind, YearMonth month, ZoneId zone) {
        Instant start = start(month, zone).minusSeconds(3600);
        Instant end = end(month, zone).plusSeconds(3600);
        return oneAssociation(device, kind, "A-01", TRANSFORMER, CIRCUIT, start, end);
    }

    private static TopologySnapshot oneAssociation(MeterId device, MeterKind kind, String associationId,
                                                   TransformerId transformer, CircuitId circuit,
                                                   Instant associationStart, Instant associationEnd) {
        Object meter = kind == MeterKind.SMART_METER ? SmartMeter.withUnknownProfile(device) : new MacroMeter(device);
        List<SmartMeter> smart = kind == MeterKind.SMART_METER ? List.of((SmartMeter) meter) : List.of();
        List<MacroMeter> macro = kind == MeterKind.TRANSFORMER_MACRO_METER ? List.of((MacroMeter) meter) : List.of();
        TopologyAssociation association = new TopologyAssociation(new AssociationId(associationId), device, kind,
                transformer, associationStart, Optional.of(associationEnd));
        return new TopologySnapshot(TOPOLOGY_VERSION, List.of(new Circuit(circuit)),
                List.of(new Transformer(transformer, circuit)), macro, smart, List.of(association));
    }

    private static TopologySnapshot topologyWithAssociations(MeterId device, MeterKind kind,
                                                             List<AssociationSpec> specs) {
        List<Circuit> circuits = specs.stream().map(AssociationSpec::circuitId).distinct().map(Circuit::new).toList();
        List<Transformer> transformers = specs.stream().map(spec -> new Transformer(spec.transformerId(), spec.circuitId()))
                .distinct().toList();
        List<TopologyAssociation> associations = specs.stream().map(spec -> new TopologyAssociation(
                new AssociationId(spec.associationId()), device, kind, spec.transformerId(), spec.start(),
                Optional.of(spec.end()))).toList();
        return new TopologySnapshot(TOPOLOGY_VERSION, circuits, transformers,
                kind == MeterKind.TRANSFORMER_MACRO_METER ? List.of(new MacroMeter(device)) : List.of(),
                kind == MeterKind.SMART_METER ? List.of(SmartMeter.withUnknownProfile(device)) : List.of(), associations);
    }

    private static TopologySnapshot fullTwoMeterTopology(MeterId macro, MeterId smart, YearMonth month) {
        Instant start = start(month, UTC).minusSeconds(3600);
        Instant end = end(month, UTC).plusSeconds(3600);
        TopologyAssociation macroAssociation = new TopologyAssociation(new AssociationId("A-M"), macro,
                MeterKind.TRANSFORMER_MACRO_METER, TRANSFORMER, start, Optional.of(end));
        TopologyAssociation smartAssociation = new TopologyAssociation(new AssociationId("A-S"), smart,
                MeterKind.SMART_METER, TRANSFORMER, start, Optional.of(end));
        return new TopologySnapshot(TOPOLOGY_VERSION, List.of(new Circuit(CIRCUIT)),
                List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(new MacroMeter(macro)),
                List.of(SmartMeter.withUnknownProfile(smart)), List.of(macroAssociation, smartAssociation));
    }

    private static Instant start(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toInstant();
    }

    private static Instant end(YearMonth month, ZoneId zone) {
        return month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant();
    }

    private static void decimalEquals(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but got " + actual.toPlainString());
    }

    private static Properties load(String resource) throws IOException {
        try (var stream = MonthlyEnergyNormalizerTest.class.getResourceAsStream("/fixtures/r7/" + resource)) {
            assertNotNull(stream, "missing synthetic fixture " + resource);
            Properties properties = new Properties();
            properties.load(stream);
            return properties;
        }
    }

    private record AssociationSpec(String associationId, TransformerId transformerId, CircuitId circuitId,
                                   Instant start, Instant end) {
        private AssociationSpec(String associationId, String transformerId, String circuitId,
                                Instant start, Instant end) {
            this(associationId, new TransformerId(transformerId), new CircuitId(circuitId), start, end);
        }
    }
}
