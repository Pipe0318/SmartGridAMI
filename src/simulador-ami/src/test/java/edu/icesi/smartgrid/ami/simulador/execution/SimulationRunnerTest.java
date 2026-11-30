package edu.icesi.smartgrid.ami.simulador.execution;

import static edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.FIELD_TERMINAL;
import static edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.MACRO_METER;
import static edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.SMART_METER;
import static edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile.RESIDENTIAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReportGenerator;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.transport.TransportEnvelope;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SimulationRunnerTest {
    private static final EntityId CIRCUIT_ID = new EntityId("C-1");
    private static final EntityId TRANSFORMER_ID = new EntityId("T-1");
    private static final EntityId SM1 = new EntityId("SM-1");
    private static final EntityId SM2 = new EntityId("SM-2");
    private static final EntityId MM1 = new EntityId("MM-1");
    private static final EntityId FT1 = new EntityId("FT-1");

    @Test
    void runsSmartMacroAndFieldTerminalStreamsAndReplaysEachSequenceDeterministically() throws Exception {
        List<SimulationRunner.Emission> firstRun = runMixedStreams();
        List<SimulationRunner.Emission> replay = runMixedStreams();

        assertEquals(firstRun, replay);
        Set<String> uniqueKeys = new HashSet<>();
        for (SimulationRunner.Emission emission : firstRun) {
            assertTrue(uniqueKeys.add(emission.sourceKind() + ":" + emission.deviceId() + ":" + emission.ordinal()),
                    "a source ordinal must be offered only once");
        }
        assertEquals(firstRun.size(), uniqueKeys.size());

        List<SimulationRunner.Emission> smartMeterReadings = firstRun.stream()
                .filter(emission -> emission.deviceId().equals(SM1))
                .sorted(Comparator.comparingLong(SimulationRunner.Emission::ordinal))
                .toList();
        assertEquals(List.of(0L, 1L, 2L), smartMeterReadings.stream()
                .map(SimulationRunner.Emission::ordinal).toList());
        BigDecimal powerAtZero = ((TelemetryReading) smartMeterReadings.get(0).payload()).activePower();
        BigDecimal powerAtOne = ((TelemetryReading) smartMeterReadings.get(1).payload()).activePower();
        BigDecimal expectedEnergy = bd("5")
                .add(powerAtZero.multiply(bd("30"), MathContext.DECIMAL128)
                        .divide(bd("3600"), MathContext.DECIMAL128))
                .add(powerAtOne.multiply(bd("30"), MathContext.DECIMAL128)
                        .divide(bd("3600"), MathContext.DECIMAL128));
        assertEquals(0, ((TelemetryReading) smartMeterReadings.get(2).payload()).cumulativeKwh()
                .compareTo(expectedEnergy));
        assertEquals("2026-01-01 00:00:30",
                ((TelemetryReading) smartMeterReadings.get(1).payload()).timestamp());
    }

    @Test
    void capsActiveAndQueuedStreamsAndBackpressuresWhenTheConsumerIsSlow() throws Exception {
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var concurrentHandlers = new AtomicInteger();
        var peakHandlers = new AtomicInteger();
        var sourceReads = new AtomicInteger();
        Iterator<SimulationRunner.DeviceStream> streams = mixedStreams(1, sourceReads);

        AtomicReference<SimulationRunner.RunSummary> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread runnerThread = new Thread(() -> {
            try {
                result.set(SimulationRunner.run(streams, options(2, 1), emission -> {
                    int active = concurrentHandlers.incrementAndGet();
                    peakHandlers.accumulateAndGet(active, Math::max);
                    entered.countDown();
                    try {
                        release.await();
                    } finally {
                        concurrentHandlers.decrementAndGet();
                    }
                }));
            } catch (Throwable thrown) {
                failure.set(thrown);
            }
        }, "test-runner-coordinator");
        runnerThread.start();
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS), "two offers should be in flight concurrently");
            assertEquals(3, sourceReads.get(), "the source must not be drained beyond workers plus pending capacity");
        } finally {
            release.countDown();
        }
        runnerThread.join(TimeUnit.SECONDS.toMillis(5));

        assertFalse(runnerThread.isAlive());
        assertEquals(null, failure.get());
        assertNotNull(result.get());
        assertEquals(2, peakHandlers.get());
        assertTrue(result.get().peakConcurrentStreams() <= 2);
        assertEquals(1, result.get().peakPendingStreams());
        assertTrue(result.get().peakOutstandingStreams() <= 3);
        assertTrue(result.get().backpressureWaits() > 0);
        assertEquals(4, result.get().dispatchedDeviceStreams());
        assertEquals(4, result.get().completedDeviceStreams());
        assertEquals(5, result.get().generatedMessages());
        assertEquals(5, result.get().attemptedEmissions());
        assertEquals(0, result.get().notOfferedMessages());
    }

    @Test
    void recordsHandlerFailureWithoutRetryingOrAbortingIndependentDevices() throws Exception {
        List<SimulationRunner.DeviceStream> streams = List.of(
                smartStream(SM1, 2), smartStream(SM2, 2));
        var attempted = new AtomicInteger();

        SimulationRunner.RunSummary summary = SimulationRunner.run(streams.iterator(), options(2, 0), emission -> {
            attempted.incrementAndGet();
            if (emission.deviceId().equals(SM1)) {
                throw new IOException("synthetic consumer failure");
            }
        });

        assertEquals(3, attempted.get(), "the failed stream is not retried");
        assertEquals(2, summary.completedEmissions());
        assertEquals(1, summary.failedEmissions());
        assertEquals(1, summary.failedDeviceStreams());
        assertEquals(1, summary.completedDeviceStreams());
        assertEquals(SM1, summary.firstFailure().orElseThrow().deviceId());
        assertEquals("synthetic consumer failure", summary.firstFailure().orElseThrow().message());
    }

    @Test
    void synchronousQueueWaitsForCompletionHandoffInsteadOfRejectingFastStreams() throws Exception {
        List<SimulationRunner.DeviceStream> streams = new ArrayList<>();
        int streamCount = 1_000;
        for (int index = 0; index < streamCount; index++) {
            EntityId meter = new EntityId("SM-RACE-" + index);
            TelemetryReading reading = new TelemetryReading(meter, TRANSFORMER_ID,
                    "2026-01-01 00:00:00", bd("120"), bd("1"), bd("0"), "Normal");
            streams.add(new SimulationRunner.DeviceStream(meter, SMART_METER, List.of(reading).iterator()));
        }

        SimulationRunner.RunSummary summary = SimulationRunner.run(streams.iterator(), options(2, 0), ignored -> { });

        assertEquals(streamCount, summary.dispatchedDeviceStreams());
        assertEquals(streamCount, summary.completedDeviceStreams());
        assertEquals(streamCount, summary.completedEmissions());
        assertEquals(0, summary.failedDeviceStreams());
        assertTrue(summary.peakConcurrentStreams() <= 2);
        assertTrue(summary.peakOutstandingStreams() <= 2);
    }

    @Test
    void interruptionCancelsWorkAndClosesOwnedWorkerThreads() throws Exception {
        var entered = new CountDownLatch(1);
        var workerThread = new AtomicReference<Thread>();
        var interruption = new AtomicReference<InterruptedException>();
        var interruptRestored = new AtomicBoolean();
        var queuedStreamEmissions = new AtomicInteger();
        Thread coordinator = new Thread(() -> {
            try {
                SimulationRunner.run(List.of(smartStream(SM1, 100), smartStream(SM2, 100)).iterator(),
                        options(1, 1), emission -> {
                            if (emission.deviceId().equals(SM2)) {
                                queuedStreamEmissions.incrementAndGet();
                            }
                            workerThread.set(Thread.currentThread());
                            entered.countDown();
                            new CountDownLatch(1).await();
                        });
            } catch (InterruptedException expected) {
                interruption.set(expected);
                interruptRestored.set(Thread.currentThread().isInterrupted());
            }
        }, "test-runner-cancel");
        coordinator.start();

        assertTrue(entered.await(5, TimeUnit.SECONDS));
        coordinator.interrupt();
        coordinator.join(TimeUnit.SECONDS.toMillis(5));

        assertFalse(coordinator.isAlive());
        assertNotNull(interruption.get());
        assertTrue(interruptRestored.get(), "the run thread preserves its interruption status");
        assertNotNull(workerThread.get());
        assertFalse(workerThread.get().isAlive(), "the runner must terminate its owned worker");
        assertEquals(0, queuedStreamEmissions.get(), "queued streams are cancelled before starting");
    }

    @Test
    void interruptionExposesAnImmutablePartialSnapshotWithoutBreakingTheInterruptedExceptionApi() throws Exception {
        var entered = new CountDownLatch(1);
        var interruption = new AtomicReference<InterruptedException>();
        Thread coordinator = new Thread(() -> {
            try {
                SimulationRunner.run(List.of(smartStream(SM1, 1)).iterator(), options(1, 0), emission -> {
                    entered.countDown();
                    new CountDownLatch(1).await();
                });
            } catch (InterruptedException expected) {
                interruption.set(expected);
            }
        }, "test-runner-partial-cancel");
        coordinator.start();
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        coordinator.interrupt();
        coordinator.join(TimeUnit.SECONDS.toMillis(5));

        assertFalse(coordinator.isAlive());
        assertNotNull(interruption.get());
        assertTrue(InterruptedException.class.isAssignableFrom(interruption.get().getClass()));
        var snapshot = ((SimulationRunner.SimulationCancellationException) interruption.get()).snapshot();
        assertEquals(1, snapshot.generatedMessages());
        assertEquals(1, snapshot.offeredMessages());
        assertEquals(0, snapshot.execution().completedEmissions());
        assertEquals(0, snapshot.execution().failedEmissions());
        assertEquals(0, snapshot.callbackOperationsInProgressOrUnknown());
        assertEquals(1, snapshot.plannedMessages().orElseThrow());
    }

    @Test
    void validatesBoundsAndHandlesAnEmptyInputWithoutCreatingDeviceWork() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> options(0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationRunner.RunOptions(1, -1, Duration.ZERO, Duration.ofSeconds(1)));
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationRunner.RunOptions(1, 0, Duration.ofMillis(-1), Duration.ofSeconds(1)));

        SimulationRunner.RunSummary summary = SimulationRunner.run(
                List.<SimulationRunner.DeviceStream>of().iterator(), options(1, 0), emission -> {
                    throw new AssertionError("no emission expected");
                });

        assertEquals(0, summary.dispatchedDeviceStreams());
        assertEquals(0, summary.generatedMessages());
        assertEquals(0, summary.peakConcurrentStreams());
    }

    @Test
    void reportsSourceFailuresWithoutLosingIndependentStreams() throws Exception {
        Iterator<TelemetryReading> brokenSource = new Iterator<>() {
            @Override
            public boolean hasNext() {
                throw new IllegalStateException("synthetic source failure");
            }

            @Override
            public TelemetryReading next() {
                throw new UnsupportedOperationException("unreachable");
            }
        };
        var delivered = new AtomicInteger();
        SimulationRunner.RunSummary summary = SimulationRunner.run(List.of(
                new SimulationRunner.DeviceStream(SM1, SMART_METER, brokenSource),
                smartStream(SM2, 2)).iterator(), options(2, 0), emission -> delivered.incrementAndGet());

        assertEquals(2, delivered.get());
        assertEquals(1, summary.failedDeviceStreams());
        assertEquals(1, summary.completedDeviceStreams());
        assertEquals(SimulationRunner.FailureStage.SOURCE, summary.firstFailure().orElseThrow().stage());
        assertEquals("synthetic source failure", summary.firstFailure().orElseThrow().message());
    }

    @Test
    void rejectsDuplicateStreamIdentityBeforeTwoSequencesCanBeAccepted() {
        EntityId duplicatedId = new EntityId("DUP-1");
        TelemetryReading payload = new TelemetryReading(duplicatedId, TRANSFORMER_ID,
                "2026-01-01 00:00:00", bd("120"), bd("2"), BigDecimal.ZERO, "BASE-TEST");
        var duplicateStream = new SimulationRunner.DeviceStream(
                duplicatedId, SMART_METER, List.of(payload).iterator());
        var emittedMessages = new ConcurrentLinkedQueue<String>();

        assertThrows(IllegalArgumentException.class, () -> SimulationRunner.run(
                List.of(duplicateStream, duplicateStream).iterator(), options(2, 0), emission ->
                        emittedMessages.add(TransportEnvelope.fromEmission("duplicate-run", emission).messageId())));
        assertTrue(emittedMessages.size() <= 1,
                "a duplicate discovered later cannot retract an emission already accepted by the callback");
    }

    @Test
    void typedNamespacesMayReuseTextualIdsAndRemainDistinctUnderConcurrentExecution() throws Exception {
        EntityId sharedText = new EntityId("SHARED");
        TelemetryReading smartPayload = new TelemetryReading(sharedText, TRANSFORMER_ID,
                "2026-01-01 00:00:00", bd("120"), bd("2"), BigDecimal.ZERO, "BASE-TEST");
        TelemetryReading macroPayload = new TelemetryReading(sharedText, TRANSFORMER_ID,
                "2026-01-01 00:00:00", bd("120"), bd("2"), BigDecimal.ZERO, "BASE-TEST");
        var messages = new ConcurrentLinkedQueue<String>();

        var summary = SimulationRunner.run(List.of(
                new SimulationRunner.DeviceStream(sharedText, SMART_METER, List.of(smartPayload).iterator()),
                new SimulationRunner.DeviceStream(sharedText, MACRO_METER, List.of(macroPayload).iterator()))
                .iterator(), options(2, 0), emission -> messages.add(
                        TransportEnvelope.fromEmission("namespace-run", emission).messageId()));

        assertEquals(2, summary.completedEmissions());
        assertEquals(2, new HashSet<>(messages).size());
    }

    private static List<SimulationRunner.Emission> runMixedStreams() throws InterruptedException {
        List<SimulationRunner.Emission> received = java.util.Collections.synchronizedList(new ArrayList<>());
        var workerThreads = new ConcurrentLinkedQueue<Thread>();
        SimulationRunner.RunSummary summary = SimulationRunner.run(mixedStreams(3), options(3, 1), emission -> {
            workerThreads.add(Thread.currentThread());
            received.add(emission);
        });
        assertEquals(4, summary.completedDeviceStreams());
        assertEquals(11, summary.generatedMessages());
        assertEquals(11, summary.attemptedEmissions());
        assertEquals(11, summary.completedEmissions());
        assertEquals(0, summary.notOfferedMessages());
        assertEquals(0, summary.failedDeviceStreams());
        assertTrue(summary.peakConcurrentStreams() <= 3);
        assertTrue(workerThreads.stream().distinct().count() <= 3);
        assertTrue(workerThreads.stream().allMatch(thread -> !thread.isAlive()),
                "normal completion must terminate all runner-owned threads before returning");
        for (EntityId deviceId : List.of(SM1, SM2, MM1, FT1)) {
            List<Long> expectedOrdinals = deviceId.equals(FT1) ? List.of(0L, 1L) : List.of(0L, 1L, 2L);
            assertEquals(expectedOrdinals, received.stream()
                    .filter(emission -> emission.deviceId().equals(deviceId))
                    .map(SimulationRunner.Emission::ordinal).toList());
        }
        return received.stream()
                .sorted(Comparator.comparing((SimulationRunner.Emission e) -> e.sourceKind().name())
                        .thenComparing(e -> e.deviceId().value())
                        .thenComparingLong(SimulationRunner.Emission::ordinal))
                .toList();
    }

    private static Iterator<SimulationRunner.DeviceStream> mixedStreams(int telemetryCount) {
        return mixedStreams(telemetryCount, new AtomicInteger());
    }

    private static Iterator<SimulationRunner.DeviceStream> mixedStreams(
            int telemetryCount, AtomicInteger streamsCreated) {
        var topology = topology();
        List<Supplier<SimulationRunner.DeviceStream>> factories = List.of(
                () -> smartStream(topology, SM1, telemetryCount),
                () -> smartStream(topology, SM2, telemetryCount),
                () -> macroStream(topology, MM1, telemetryCount),
                () -> {
                    var reports = FieldReportGenerator.generate(topology, FT1, List.of(
                            new FieldReportGenerator.ScheduledReport(FieldReport.ReportKind.PRIMARY_FUSE_BLOWN,
                                    new EntityId("FUSE-1"), Instant.parse("2026-01-01T00:00:00Z")),
                            new FieldReportGenerator.ScheduledReport(FieldReport.ReportKind.SERVICE_CONNECTION_TAMPERING,
                                    new EntityId("SERVICE-1"), Instant.parse("2026-01-01T00:01:00Z"))));
                    return new SimulationRunner.DeviceStream(FT1, FIELD_TERMINAL, reports);
                });
        return new Iterator<>() {
            private int index;

            @Override
            public boolean hasNext() {
                return index < factories.size();
            }

            @Override
            public SimulationRunner.DeviceStream next() {
                streamsCreated.incrementAndGet();
                return factories.get(index++).get();
            }
        };
    }

    private static SimulationRunner.DeviceStream smartStream(EntityId meterId, int sampleCount) {
        return smartStream(topology(), meterId, sampleCount);
    }

    private static SimulationRunner.DeviceStream smartStream(
            TopologySnapshot topology, EntityId meterId, int sampleCount) {
        return new SimulationRunner.DeviceStream(meterId, SMART_METER,
                TelemetryGenerator.generateSmartMeter(topology, meterId, RESIDENTIAL,
                        request(sampleCount), seededProfile()));
    }

    private static SimulationRunner.DeviceStream macroStream(
            TopologySnapshot topology, EntityId meterId, int sampleCount) {
        return new SimulationRunner.DeviceStream(meterId, MACRO_METER,
                TelemetryGenerator.generateMacroMeter(topology, meterId, request(sampleCount), seededProfile()));
    }

    private static TelemetryGenerator.GenerationRequest request(int sampleCount) {
        return new TelemetryGenerator.GenerationRequest(
                52L, Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"),
                Duration.ofSeconds(30), sampleCount, bd("5"), "BASE-TEST");
    }

    private static TelemetryGenerator.MeasurementProfile seededProfile() {
        return context -> {
            int cents = new SplittableRandom(context.sampleSeed()).nextInt(100, 301);
            return new TelemetryGenerator.Measurements(bd("120"), BigDecimal.valueOf(cents, 2));
        };
    }

    private static SimulationRunner.RunOptions options(int active, int pending) {
        return new SimulationRunner.RunOptions(active, pending, Duration.ZERO, Duration.ofSeconds(2));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private static TopologySnapshot topology() {
        return new TopologySnapshot(
                List.of(new Circuit(CIRCUIT_ID)),
                List.of(new Transformer(TRANSFORMER_ID, CIRCUIT_ID)),
                List.of(new SmartMeter(SM1, TRANSFORMER_ID), new SmartMeter(SM2, TRANSFORMER_ID)),
                List.of(new MacroMeter(MM1, TRANSFORMER_ID)),
                List.of(new FieldTerminal(FT1)));
    }
}
