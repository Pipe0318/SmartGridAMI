package edu.icesi.smartgrid.ami.simulador.scenario;

import static edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile.RESIDENTIAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.topology.TopologyValidationException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.junit.jupiter.api.Test;

class T11ScenarioTest {
    private static final EntityId CIRCUIT_ID = new EntityId("C-1");
    private static final EntityId TRANSFORMER_ID = new EntityId("T-1");
    private static final EntityId METER_ID = new EntityId("SM-1");
    private static final EntityId TERMINAL_ID = new EntityId("FT-1");

    @Test
    void programsCriticalEventsWithCallerCodesAndCoherentThresholdMeasurements() {
        var request = request(12, Duration.ofSeconds(30));
        var plan = new CriticalScenarioPlan(12, List.of(
                CriticalTelemetryScenario.voltageDrop(1, "TEST-DROP", bd("120"), bd("110")),
                CriticalTelemetryScenario.overload(2, "TEST-LOAD", bd("5"), bd("8")),
                CriticalTelemetryScenario.tamper(3, "TEST-TAMPER"),
                CriticalTelemetryScenario.overvoltage(4, "TEST-OVER", bd("125"), bd("130")),
                CriticalTelemetryScenario.lastGasp(6, "TEST-LAST-GASP", 9, "TEST-RECOVERY", bd("0"))));
        var samples = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, request, constantProfile("120", "2"), plan));

        assertEquals(10, samples.size(), "samples 7 and 8 are suppressed during the declared outage");
        assertEquals("TEST-DROP", samples.get(1).eventCode());
        assertEquals(0, samples.get(1).voltageRms().compareTo(bd("110")));
        assertEquals("TEST-LOAD", samples.get(2).eventCode());
        assertEquals(0, samples.get(2).activePower().compareTo(bd("8")));
        assertEquals("TEST-TAMPER", samples.get(3).eventCode());
        assertEquals("TEST-OVER", samples.get(4).eventCode());
        assertEquals(0, samples.get(4).voltageRms().compareTo(bd("130")));
        assertEquals("TEST-LAST-GASP", samples.get(6).eventCode());
        assertEquals(0, samples.get(6).activePower().compareTo(BigDecimal.ZERO));
        assertEquals("TEST-RECOVERY", samples.get(7).eventCode());
        assertEquals("2026-01-01 00:04:30", samples.get(7).timestamp());
    }

    @Test
    void overloadPowerFeedsTheFollowingZeroOrderHoldInterval() {
        var request = new TelemetryGenerator.GenerationRequest(
                23L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 3, BigDecimal.ZERO, "BASE-TEST");
        var plan = new CriticalScenarioPlan(3, List.of(
                CriticalTelemetryScenario.overload(1, "LOAD", bd("5"), bd("8"))));

        var samples = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, request, constantProfile("120", "2"), plan));

        assertEquals(List.of("0", "2", "10"), samples.stream()
                .map(TelemetryReading::cumulativeKwh).map(BigDecimal::stripTrailingZeros)
                .map(BigDecimal::toPlainString).toList());
        assertEquals(List.of("2", "8", "2"), samples.stream()
                .map(TelemetryReading::activePower).map(BigDecimal::stripTrailingZeros)
                .map(BigDecimal::toPlainString).toList());
    }

    @Test
    void overloadAtDifferentOrdinalsAndCadencesKeepsTheReportedPowerAndEnergyConsistent() {
        for (int eventOrdinal = 0; eventOrdinal < 3; eventOrdinal++) {
            for (Duration cadence : List.of(Duration.ofSeconds(30), Duration.ofSeconds(60))) {
                var request = new TelemetryGenerator.GenerationRequest(
                        31L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                        cadence, 3, BigDecimal.ZERO, "BASE-TEST");
                var plan = new CriticalScenarioPlan(3, List.of(
                        CriticalTelemetryScenario.overload(eventOrdinal, "LOAD", bd("5"), bd("8"))));
                var first = readAll(ScenarioTelemetryGenerator.generateMacroMeter(
                        topology(), new EntityId("MM-1"), request, constantProfile("120", "2"), plan));
                var replay = readAll(ScenarioTelemetryGenerator.generateMacroMeter(
                        topology(), new EntityId("MM-1"), request, constantProfile("120", "2"), plan));
                assertEquals(0, first.get(eventOrdinal).activePower().compareTo(bd("8")));
                BigDecimal intervalHours = BigDecimal.valueOf(cadence.getSeconds())
                        .divide(bd("3600"), java.math.MathContext.DECIMAL128);
                BigDecimal expected = BigDecimal.ZERO;
                for (int ordinal = 0; ordinal < first.size(); ordinal++) {
                    if (ordinal > 0) {
                        expected = expected.add(first.get(ordinal - 1).activePower()
                                .multiply(intervalHours, java.math.MathContext.DECIMAL128));
                    }
                    assertEquals(0, expected.compareTo(first.get(ordinal).cumulativeKwh()),
                            "event ordinal=" + eventOrdinal + ", cadence=" + cadence + ", sample=" + ordinal);
                    if (ordinal != eventOrdinal) {
                        assertEquals(0, first.get(ordinal).activePower().compareTo(bd("2")),
                                "normal profile power resumes outside the overload ordinal");
                    }
                }
                assertEquals(first, replay);
            }
        }
    }

    @Test
    void lastGaspEdgesRetainEverySimulatedIntervalWhileSuppressingOnlyTransmission() {
        var zeroSampleRequest = new TelemetryGenerator.GenerationRequest(
                34L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 0, BigDecimal.ZERO, "BASE-TEST");
        var oneSampleRequest = new TelemetryGenerator.GenerationRequest(
                34L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 1, BigDecimal.ZERO, "BASE-TEST");
        var twoSampleRequest = new TelemetryGenerator.GenerationRequest(
                34L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 2, BigDecimal.ZERO, "BASE-TEST");
        var immediateRecovery = new CriticalScenarioPlan(2, List.of(
                CriticalTelemetryScenario.lastGasp(0, "LAST", 1, "RECOVERY", bd("1.5"))));
        var oneSampleLastGasp = new CriticalScenarioPlan(1, List.of(
                CriticalTelemetryScenario.lastGasp(0, "LAST", bd("1.5"))));
        var immediate = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, twoSampleRequest, constantProfile("120", "2"),
                immediateRecovery));
        var multiGapRequest = new TelemetryGenerator.GenerationRequest(
                34L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 4, BigDecimal.ZERO, "BASE-TEST");
        var multiGap = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, multiGapRequest, constantProfile("120", "2"),
                new CriticalScenarioPlan(4, List.of(
                        CriticalTelemetryScenario.lastGasp(0, "LAST", 3, "RECOVERY", bd("1.5"))))));
        var finalSampleRequest = new TelemetryGenerator.GenerationRequest(
                34L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 3, BigDecimal.ZERO, "BASE-TEST");
        var finalLastGasp = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, finalSampleRequest, constantProfile("120", "2"),
                new CriticalScenarioPlan(3, List.of(
                        CriticalTelemetryScenario.lastGasp(2, "LAST-FINAL", bd("1.5"))))));

        assertTrue(readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, zeroSampleRequest, constantProfile("120", "2"),
                CriticalScenarioPlan.empty(0))).isEmpty());
        assertEquals(1, readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, oneSampleRequest, constantProfile("120", "2"),
                CriticalScenarioPlan.empty(1))).size());
        var single = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, oneSampleRequest, constantProfile("120", "2"),
                oneSampleLastGasp));
        assertEquals(1, single.size());
        assertEquals("LAST", single.getFirst().eventCode());
        assertEquals(0, single.getFirst().activePower().compareTo(bd("1.5")));
        assertEquals(2, immediate.size());
        assertEquals(0, immediate.get(0).cumulativeKwh().compareTo(BigDecimal.ZERO));
        assertEquals("RECOVERY", immediate.get(1).eventCode());
        assertEquals(0, immediate.get(1).cumulativeKwh().compareTo(bd("1.5")));
        assertEquals(2, multiGap.size(), "the two intermediate outage payloads are intentionally suppressed");
        assertEquals(0, multiGap.get(1).cumulativeKwh().compareTo(bd("4.5")),
                "energy covers all three elapsed outage intervals, despite omitted transmissions");
        assertEquals(0, multiGap.get(1).activePower().compareTo(bd("2")),
                "recovery resumes the profile without resetting cumulative energy");
        assertEquals(3, finalLastGasp.size(), "a final last-gasp event does not require a later recovery reading");
        assertEquals("LAST-FINAL", finalLastGasp.getLast().eventCode());
        assertEquals(0, finalLastGasp.getLast().activePower().compareTo(bd("1.5")));
        assertEquals(0, finalLastGasp.getLast().cumulativeKwh().compareTo(bd("4")));
    }

    @Test
    void outageSuppressesIntermediateReadingsAndHoldsEnergyAtConfiguredZeroPower() {
        var request = new TelemetryGenerator.GenerationRequest(
                17L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofHours(1), 5, bd("10"), "BASE-TEST");
        var plan = new CriticalScenarioPlan(5, List.of(
                CriticalTelemetryScenario.lastGasp(1, "LAST-TEST", 4, "RECOVERY-TEST", BigDecimal.ZERO)));

        var readings = readAll(ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, request, constantProfile("120", "2"), plan));

        assertEquals(List.of("2026-01-01 00:00:00", "2026-01-01 01:00:00", "2026-01-01 04:00:00"),
                readings.stream().map(TelemetryReading::timestamp).toList());
        assertEquals(0, readings.get(1).cumulativeKwh().compareTo(bd("12")));
        assertEquals(0, readings.get(2).cumulativeKwh().compareTo(bd("12")),
                "the explicitly configured zero-power outage does not add energy");
    }

    @Test
    void scenarioOutputIsRepeatableAndEmptyPlanPreservesTheT10Sequence() {
        var request = request(4, Duration.ofSeconds(60));
        var plan = new CriticalScenarioPlan(4, List.of(
                CriticalTelemetryScenario.tamper(2, "CALLER-TAMPER")));
        TelemetryGenerator.MeasurementProfile profile = context -> {
            int seededPower = new java.util.SplittableRandom(context.sampleSeed()).nextInt(100, 200);
            return new TelemetryGenerator.Measurements(bd("120"), BigDecimal.valueOf(seededPower, 2));
        };

        var first = readAll(ScenarioTelemetryGenerator.generateMacroMeter(
                topology(), new EntityId("MM-1"), request, profile, plan));
        var second = readAll(ScenarioTelemetryGenerator.generateMacroMeter(
                topology(), new EntityId("MM-1"), request, profile, plan));
        var plain = readAll(TelemetryGenerator.generateMacroMeter(
                topology(), new EntityId("MM-1"), request, profile));
        var emptyPlan = readAll(ScenarioTelemetryGenerator.generateMacroMeter(
                topology(), new EntityId("MM-1"), request, profile, CriticalScenarioPlan.empty(4)));

        assertEquals(first, second);
        assertEquals(plain, emptyPlan);
        assertEquals("CALLER-TAMPER", first.get(2).eventCode());
    }

    @Test
    void rejectsThresholdInconsistencyOverlappingSchedulesAndDifferentSampleCounts() {
        assertThrows(IllegalArgumentException.class, () -> CriticalTelemetryScenario.voltageDrop(
                0, "DROP", bd("120"), bd("120")));
        assertThrows(IllegalArgumentException.class, () -> CriticalTelemetryScenario.overload(
                0, "LOAD", bd("5"), bd("4")));
        assertThrows(IllegalArgumentException.class, () -> CriticalTelemetryScenario.overvoltage(
                0, "OVER", bd("120"), bd("119")));
        assertThrows(IllegalArgumentException.class, () -> new CriticalScenarioPlan(4, List.of(
                CriticalTelemetryScenario.lastGasp(0, "LAST", 3, "RECOVERY", BigDecimal.ZERO),
                CriticalTelemetryScenario.tamper(2, "TAMPER"))));
        assertThrows(IllegalArgumentException.class, () -> new CriticalScenarioPlan(2, List.of(
                CriticalTelemetryScenario.tamper(1, "ONE"),
                CriticalTelemetryScenario.tamper(1, "DUPLICATE"))));
        assertThrows(IllegalArgumentException.class, () -> new CriticalScenarioPlan(2, List.of(
                CriticalTelemetryScenario.tamper(2, "OUT-OF-RANGE"))));
        assertThrows(IllegalArgumentException.class, () -> ScenarioTelemetryGenerator.generateSmartMeter(
                topology(), METER_ID, RESIDENTIAL, request(3, Duration.ofSeconds(30)),
                constantProfile("120", "1"), CriticalScenarioPlan.empty(1)));
    }

    @Test
    void createsSeparateFieldReportsForTheFourDocumentedExamples() {
        var topology = topology();
        List<FieldReportGenerator.ScheduledReport> schedule = List.of(
                report(FieldReport.ReportKind.PRIMARY_FUSE_BLOWN, "FUSE-1", "2026-01-01T00:00:00Z"),
                report(FieldReport.ReportKind.DIELECTRIC_OIL_DEGRADATION, "T-1", "2026-01-01T00:01:00Z"),
                report(FieldReport.ReportKind.SERVICE_CONNECTION_TAMPERING, "SERVICE-1", "2026-01-01T00:02:00Z"),
                report(FieldReport.ReportKind.TRANSFORMER_OVERLOADED, "T-1", "2026-01-01T00:03:00Z"));

        var reports = readAll(FieldReportGenerator.generate(topology, TERMINAL_ID, schedule));
        var repeatedReports = readAll(FieldReportGenerator.generate(topology, TERMINAL_ID, schedule));

        assertEquals(4, reports.size());
        assertEquals(reports, repeatedReports);
        assertEquals(List.of(FieldReport.ReportKind.PRIMARY_FUSE_BLOWN,
                        FieldReport.ReportKind.DIELECTRIC_OIL_DEGRADATION,
                        FieldReport.ReportKind.SERVICE_CONNECTION_TAMPERING,
                        FieldReport.ReportKind.TRANSFORMER_OVERLOADED),
                reports.stream().map(FieldReport::reportKind).toList());
        assertTrue(reports.stream().allMatch(report -> report.terminalId().equals(TERMINAL_ID)));
        assertFalse(reports.stream().anyMatch(TelemetryReading.class::isInstance),
                "field reports are a separate model, not R12 telemetry records");
    }

    @Test
    void fieldReportGenerationValidatesTerminalAndKnownTransformerAssets() {
        var schedule = List.of(report(
                FieldReport.ReportKind.TRANSFORMER_OVERLOADED, "T-unknown", "2026-01-01T00:00:00Z"));

        assertThrows(TopologyValidationException.class,
                () -> FieldReportGenerator.generate(topology(), new EntityId("FT-missing"), schedule));
        assertThrows(TopologyValidationException.class,
                () -> FieldReportGenerator.generate(topology(), TERMINAL_ID, schedule));
    }

    private static FieldReportGenerator.ScheduledReport report(
            FieldReport.ReportKind kind, String assetId, String instant) {
        return new FieldReportGenerator.ScheduledReport(
                kind, new EntityId(assetId), Instant.parse(instant));
    }

    private static TelemetryGenerator.GenerationRequest request(int count, Duration cadence) {
        return new TelemetryGenerator.GenerationRequest(
                2026L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                cadence, count, bd("10"), "BASE-TEST");
    }

    private static TelemetryGenerator.MeasurementProfile constantProfile(String voltage, String power) {
        return context -> new TelemetryGenerator.Measurements(bd(voltage), bd(power));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private static TopologySnapshot topology() {
        return new TopologySnapshot(
                List.of(new Circuit(CIRCUIT_ID)),
                List.of(new Transformer(TRANSFORMER_ID, CIRCUIT_ID)),
                List.of(new SmartMeter(METER_ID, TRANSFORMER_ID)),
                List.of(new MacroMeter(new EntityId("MM-1"), TRANSFORMER_ID)),
                List.of(new FieldTerminal(TERMINAL_ID)));
    }

    private static <T> List<T> readAll(Iterator<T> values) {
        List<T> result = new ArrayList<>();
        values.forEachRemaining(result::add);
        return List.copyOf(result);
    }
}
