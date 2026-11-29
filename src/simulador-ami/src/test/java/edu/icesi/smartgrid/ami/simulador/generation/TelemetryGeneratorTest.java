package edu.icesi.smartgrid.ami.simulador.generation;

import static edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile.COMMERCIAL;
import static edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile.INDUSTRIAL;
import static edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile.RESIDENTIAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.topology.TopologyValidationException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TelemetryGeneratorTest {
    private static final EntityId CIRCUIT_ID = new EntityId("C-1");
    private static final EntityId TRANSFORMER_ID = new EntityId("T-1");
    private static final EntityId SMART_METER_ID = new EntityId("SM-1");
    private static final EntityId MACRO_METER_ID = new EntityId("MM-1");

    @Test
    void emitsSevenFieldSamplesForSmartAndMacroMetersFromValidatedTopology() {
        var request = request(44L, Duration.ofSeconds(30), 2);
        var topology = topology();
        var macroProfileCategory = new AtomicReference<Optional<TelemetryGenerator.ConsumerProfile>>();
        var macroProfile = (TelemetryGenerator.MeasurementProfile) context -> {
            macroProfileCategory.set(context.consumerProfile());
            return new TelemetryGenerator.Measurements(new BigDecimal("120"), new BigDecimal("3.0"));
        };
        var smartSamples = readAll(TelemetryGenerator.generateSmartMeter(
                topology, SMART_METER_ID, RESIDENTIAL, request, constantProfile("1.5")));
        var macroSamples = readAll(TelemetryGenerator.generateMacroMeter(
                topology, MACRO_METER_ID, request, macroProfile));

        assertEquals(2, smartSamples.size());
        assertEquals(2, macroSamples.size());
        assertEquals(7, TelemetryReading.class.getRecordComponents().length);
        assertEquals(SMART_METER_ID, smartSamples.getFirst().meterId());
        assertEquals(TRANSFORMER_ID, smartSamples.getFirst().transformerId());
        assertEquals(MACRO_METER_ID, macroSamples.getFirst().meterId());
        assertEquals(TRANSFORMER_ID, macroSamples.getFirst().transformerId());
        assertEquals("NORMAL", smartSamples.getFirst().eventCode(), "candidate fixture code only");
        assertEquals("2026-01-01 00:00:00", smartSamples.getFirst().timestamp());
        assertEquals("2026-01-01 00:00:30", smartSamples.get(1).timestamp());
        assertEquals(Optional.empty(), macroProfileCategory.get());
    }

    @Test
    void integratesThePreviousSamplePowerAsAConsistentZeroOrderHold() {
        var samples = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL,
                request(8L, Duration.ofSeconds(30), 3), constantProfile("2.0")));
        BigDecimal initial = new BigDecimal("10.0");
        BigDecimal expectedPerInterval = new BigDecimal("2.0")
                .multiply(BigDecimal.valueOf(30))
                .divide(BigDecimal.valueOf(3600), MathContext.DECIMAL128);

        assertEquals(initial, samples.get(0).cumulativeKwh());
        assertEquals(initial.add(expectedPerInterval), samples.get(1).cumulativeKwh());
        assertEquals(initial.add(expectedPerInterval.multiply(BigDecimal.valueOf(2))),
                samples.get(2).cumulativeKwh());
        assertEquals(new BigDecimal("2.0"), samples.get(0).activePower());
    }

    @Test
    void sameSeedProfileAndCadenceProduceIdenticalSamplesAcrossRuns() {
        var request = request(987654321L, Duration.ofSeconds(60), 8);
        var profile = seededProfile();

        var firstRun = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, COMMERCIAL, request, profile));
        var secondRun = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, COMMERCIAL, request, profile));

        assertEquals(firstRun, secondRun);
        assertEquals("2026-01-01 00:01:00", firstRun.get(1).timestamp());
    }

    @Test
    void sourceCadencesChangeOnlyTheTimelineAndIntegratedEnergy() {
        var profile = constantProfile("2.0");
        var thirtySecond = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL,
                request(82L, Duration.ofSeconds(30), 2), profile));
        var sixtySecond = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL,
                request(82L, Duration.ofSeconds(60), 2), profile));

        assertEquals(thirtySecond.get(1).activePower(), sixtySecond.get(1).activePower());
        assertEquals("2026-01-01 00:00:30", thirtySecond.get(1).timestamp());
        assertEquals("2026-01-01 00:01:00", sixtySecond.get(1).timestamp());
        BigDecimal thirtySecondEnergy = thirtySecond.get(1).cumulativeKwh()
                .subtract(thirtySecond.get(0).cumulativeKwh());
        BigDecimal sixtySecondEnergy = sixtySecond.get(1).cumulativeKwh()
                .subtract(sixtySecond.get(0).cumulativeKwh());
        assertTrue(sixtySecondEnergy.compareTo(thirtySecondEnergy) > 0);
    }

    @Test
    void perDeviceSeedsMakeOutputIndependentOfDeviceInvocationOrder() {
        var topology = topologyWithTwoMeters();
        var request = request(27L, Duration.ofSeconds(30), 5);
        var profile = seededProfile();
        var meter1 = new EntityId("SM-1");
        var meter2 = new EntityId("SM-2");
        var meter1First = readAll(TelemetryGenerator.generateSmartMeter(
                topology, meter1, INDUSTRIAL, request, profile));
        var meter2Second = readAll(TelemetryGenerator.generateSmartMeter(
                topology, meter2, INDUSTRIAL, request, profile));
        var meter2First = readAll(TelemetryGenerator.generateSmartMeter(
                topology, meter2, INDUSTRIAL, request, profile));
        var meter1Second = readAll(TelemetryGenerator.generateSmartMeter(
                topology, meter1, INDUSTRIAL, request, profile));

        assertEquals(meter1First, meter1Second);
        assertEquals(meter2First, meter2Second);
    }

    @Test
    void callerSuppliedProfilesCoverAllCategoriesWithoutBuiltInCurves() {
        var profile = (TelemetryGenerator.MeasurementProfile) context -> {
            BigDecimal power = switch (context.consumerProfile().orElseThrow()) {
                case RESIDENTIAL -> new BigDecimal("0.25");
                case COMMERCIAL -> new BigDecimal("0.75");
                case INDUSTRIAL -> new BigDecimal("1.25");
            };
            return new TelemetryGenerator.Measurements(new BigDecimal("120"), power);
        };
        var request = request(3L, Duration.ofSeconds(30), 2);

        var residential = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL, request, profile));
        var commercial = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, COMMERCIAL, request, profile));
        var industrial = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, INDUSTRIAL, request, profile));

        assertNotEquals(residential.get(0).activePower(), commercial.get(0).activePower());
        assertNotEquals(commercial.get(0).activePower(), industrial.get(0).activePower());
        assertEquals(residential.get(0).voltageRms(), commercial.get(0).voltageRms());
        assertEquals(residential.get(0).timestamp(), industrial.get(0).timestamp());
        assertNotEquals(residential.get(1).cumulativeKwh(), commercial.get(1).cumulativeKwh());
    }

    @Test
    void seedChangeAffectsOnlyValuesProducedByTheCallerProfile() {
        var profile = seededProfile();
        var firstRequest = request(10L, Duration.ofSeconds(30), 3);
        var secondRequest = request(11L, Duration.ofSeconds(30), 3);
        var first = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL, firstRequest, profile));
        var second = readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL, secondRequest, profile));

        assertEquals(first.getFirst().meterId(), second.getFirst().meterId());
        assertEquals(first.getFirst().transformerId(), second.getFirst().transformerId());
        assertEquals(first.getFirst().timestamp(), second.getFirst().timestamp());
        assertEquals(first.getFirst().voltageRms(), second.getFirst().voltageRms());
        assertEquals(first.getFirst().cumulativeKwh(), second.getFirst().cumulativeKwh());
        assertEquals(first.getFirst().eventCode(), second.getFirst().eventCode());
        assertNotEquals(first.getFirst().activePower(), second.getFirst().activePower());
    }

    @Test
    void rejectsDevicesMissingFromTheValidatedTopologyAndInvalidGenerationBounds() {
        assertThrows(TopologyValidationException.class, () -> TelemetryGenerator.generateSmartMeter(
                topology(), new EntityId("SM-missing"), RESIDENTIAL,
                request(1L, Duration.ofSeconds(30), 1), constantProfile("1")));
        assertThrows(IllegalArgumentException.class,
                () -> request(1L, Duration.ZERO, 1));
        assertThrows(IllegalArgumentException.class, () -> new TelemetryGenerator.GenerationRequest(
                1L, Instant.parse("2026-01-01T00:00:00.500Z"), ZoneId.of("UTC"),
                Duration.ofSeconds(30), 1, BigDecimal.ZERO, "NORMAL"));
        assertThrows(IllegalArgumentException.class,
                () -> request(1L, Duration.ofMillis(500), 1));
        assertThrows(IllegalArgumentException.class,
                () -> request(1L, Duration.ofSeconds(30), -1));
        var emptySequence = TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL,
                request(1L, Duration.ofSeconds(30), 0), constantProfile("1"));
        assertTrue(readAll(emptySequence).isEmpty());
    }

    @Test
    void telemetryProjectionRejectsImpossibleCalendarTimestamps() {
        assertThrows(IllegalArgumentException.class, () -> new TelemetryReading(
                SMART_METER_ID, TRANSFORMER_ID, "2026-02-30 10:00:00",
                new BigDecimal("120"), new BigDecimal("1"), new BigDecimal("10"), "NORMAL"));
    }

    @Test
    void preservesUnambiguousZoneProjectionsAndRejectsRunsThatSampleTheDstOverlap() {
        var utc = requestAt(Instant.parse("2026-11-01T05:59:30Z"), ZoneId.of("UTC"),
                Duration.ofSeconds(30), 3);
        var bogota = requestAt(Instant.parse("2026-11-01T05:59:30Z"), ZoneId.of("America/Bogota"),
                Duration.ofSeconds(30), 3);
        assertEquals(List.of("2026-11-01 05:59:30", "2026-11-01 06:00:00", "2026-11-01 06:00:30"),
                readAll(TelemetryGenerator.generateSmartMeter(topology(), SMART_METER_ID, RESIDENTIAL,
                        utc, constantProfile("2.0"))).stream().map(TelemetryReading::timestamp).toList());
        assertEquals(List.of("2026-11-01 00:59:30", "2026-11-01 01:00:00", "2026-11-01 01:00:30"),
                readAll(TelemetryGenerator.generateSmartMeter(topology(), SMART_METER_ID, RESIDENTIAL,
                        bogota, constantProfile("2.0"))).stream().map(TelemetryReading::timestamp).toList());

        assertThrows(IllegalArgumentException.class,
                () -> requestAt(Instant.parse("2026-11-01T05:59:30Z"), ZoneId.of("America/New_York"),
                        Duration.ofSeconds(30), 3),
                "both 01:00 labels in the fall-back overlap cannot be distinguished without an offset");
    }

    @Test
    void representsSpringForwardAndRejectsOnlyInstantRangesOutsideR12CalendarBounds() {
        var springForward = requestAt(Instant.parse("2026-03-08T06:59:30Z"),
                ZoneId.of("America/New_York"), Duration.ofSeconds(30), 2);
        assertEquals(List.of("2026-03-08 01:59:30", "2026-03-08 03:00:00"),
                readAll(TelemetryGenerator.generateSmartMeter(topology(), SMART_METER_ID, RESIDENTIAL,
                        springForward, constantProfile("2.0"))).stream()
                        .map(TelemetryReading::timestamp).toList());

        Instant lastWholeR12Second = java.time.LocalDateTime.of(9999, 12, 31, 23, 59, 59)
                .toInstant(java.time.ZoneOffset.UTC);
        var upperBoundary = requestAt(lastWholeR12Second, ZoneId.of("UTC"), Duration.ofSeconds(1), 1);
        assertEquals("9999-12-31 23:59:59", readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL, upperBoundary, constantProfile("2.0")))
                .getFirst().timestamp());
        assertThrows(IllegalArgumentException.class,
                () -> requestAt(lastWholeR12Second, ZoneId.of("UTC"), Duration.ofSeconds(1), 2));
        Instant firstWholeR12Second = java.time.LocalDateTime.of(1, 1, 1, 0, 0, 0)
                .toInstant(java.time.ZoneOffset.UTC);
        assertEquals("0001-01-01 00:00:00", readAll(TelemetryGenerator.generateSmartMeter(
                topology(), SMART_METER_ID, RESIDENTIAL,
                requestAt(firstWholeR12Second, ZoneId.of("UTC"), Duration.ofSeconds(1), 1),
                constantProfile("2.0"))).getFirst().timestamp());
    }

    private static TelemetryGenerator.GenerationRequest request(long seed, Duration cadence, int count) {
        return new TelemetryGenerator.GenerationRequest(
                seed,
                Instant.parse("2026-01-01T00:00:00Z"),
                ZoneId.of("UTC"),
                cadence,
                count,
                new BigDecimal("10.0"),
                "NORMAL");
    }

    private static TelemetryGenerator.GenerationRequest requestAt(
            Instant start, ZoneId zone, Duration cadence, int count) {
        return new TelemetryGenerator.GenerationRequest(
                7L, start, zone, cadence, count, BigDecimal.ZERO, "NORMAL");
    }

    private static TelemetryGenerator.MeasurementProfile constantProfile(String activePowerKw) {
        return context -> new TelemetryGenerator.Measurements(
                new BigDecimal("120.0"), new BigDecimal(activePowerKw));
    }

    private static TelemetryGenerator.MeasurementProfile seededProfile() {
        return context -> {
            int variation = new SplittableRandom(context.sampleSeed()).nextInt(1000);
            return new TelemetryGenerator.Measurements(
                    new BigDecimal("120.0"), BigDecimal.valueOf(variation).movePointLeft(3));
        };
    }

    private static TopologySnapshot topology() {
        return new TopologySnapshot(
                List.of(new Circuit(CIRCUIT_ID)),
                List.of(new Transformer(TRANSFORMER_ID, CIRCUIT_ID)),
                List.of(new SmartMeter(SMART_METER_ID, TRANSFORMER_ID)),
                List.of(new MacroMeter(MACRO_METER_ID, TRANSFORMER_ID)),
                List.of());
    }

    private static TopologySnapshot topologyWithTwoMeters() {
        return new TopologySnapshot(
                List.of(new Circuit(CIRCUIT_ID)),
                List.of(new Transformer(TRANSFORMER_ID, CIRCUIT_ID)),
                List.of(new SmartMeter(new EntityId("SM-1"), TRANSFORMER_ID),
                        new SmartMeter(new EntityId("SM-2"), TRANSFORMER_ID)),
                List.of(), List.of());
    }

    private static List<TelemetryReading> readAll(Iterator<TelemetryReading> readings) {
        List<TelemetryReading> result = new ArrayList<>();
        readings.forEachRemaining(result::add);
        return List.copyOf(result);
    }
}
