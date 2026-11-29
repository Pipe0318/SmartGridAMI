package edu.icesi.smartgrid.ami.simulador.execution;

import static edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.FIELD_TERMINAL;
import static edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.MACRO_METER;
import static edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.SMART_METER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.DeviceCounts;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.FailureSelector;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.Profile;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.GenerationRequest;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.Measurements;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.scenario.CriticalScenarioPlan;
import edu.icesi.smartgrid.ami.simulador.scenario.CriticalTelemetryScenario;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReportGenerator;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.TransportEnvelope;
import edu.icesi.smartgrid.ami.simulador.transport.TransportResult;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class T14SimulationRunExecutorTest {
    @Test
    void replaysCompleteTopologyFlowDeterministicallyAndAggregatesMetricsPastRingEviction() throws Exception {
        TopologySnapshot topology = topology();
        SimulationRunConfiguration firstConfig = configuration("replay-a", Profile.REPLAY, Map.of());
        SimulationRunConfiguration secondConfig = configuration("replay-b", Profile.REPLAY, Map.of());
        SimulationRunConfiguration burstConfig = configuration("burst-c", Profile.BURST, Map.of());
        CapturingAdapter firstAdapter = new CapturingAdapter(Map.of());
        CapturingAdapter secondAdapter = new CapturingAdapter(Map.of());
        CapturingAdapter burstAdapter = new CapturingAdapter(Map.of());

        RunManifest first = execute(firstConfig, topology, firstAdapter);
        RunManifest second = execute(secondConfig, topology, secondAdapter);
        RunManifest burst = execute(burstConfig, topology, burstAdapter);

        assertEquals(RunManifest.Status.COMPLETED, first.status());
        assertEquals(4, first.execution().dispatchedDeviceStreams());
        assertEquals(10, first.generatedMessages());
        assertEquals(10, first.transport().totalAttempts());
        assertEquals(10, first.transport().acknowledged());
        assertEquals(4, first.transport().byDevice().size());
        assertEquals(0, first.transport().untrackedDeviceAttempts());
        assertEquals(2, first.retainedAttemptRecords());
        assertEquals(8, first.evictedAttemptRecords());
        assertEquals(2, first.execution().peakConcurrentStreams());
        assertEquals(Duration.ofSeconds(60), first.simulatedDuration());
        assertTrue(!first.wallDuration().isNegative());
        assertEquals(logicalPayloads(firstAdapter.messages), logicalPayloads(secondAdapter.messages));
        assertEquals(logicalPayloads(firstAdapter.messages), logicalPayloads(burstAdapter.messages));
        assertEquals(Duration.ZERO, burst.configuration().executionOptions().minimumWallInterval());
        assertEquals(first.simulatedDuration(), burst.simulatedDuration());
        assertNotEquals(firstAdapter.messages.getFirst().runId(), secondAdapter.messages.getFirst().runId());
        assertEquals(1, firstAdapter.closeCount.get());
        assertEquals(1, secondAdapter.closeCount.get());
        assertEquals(1, burstAdapter.closeCount.get());

        List<TransportEnvelope> orderedSmartMeter = firstAdapter.messages.stream()
                .filter(message -> message.deviceId().equals(new EntityId("SM-1")))
                .sorted(java.util.Comparator.comparingLong(TransportEnvelope::sequenceNumber)).toList();
        TelemetryReading sample0 = (TelemetryReading) orderedSmartMeter.get(0).payload();
        TelemetryReading sample1 = (TelemetryReading) orderedSmartMeter.get(1).payload();
        TelemetryReading sample2 = (TelemetryReading) orderedSmartMeter.get(2).payload();
        assertEquals("SYNTHETIC_TAMPER", sample1.eventCode());
        assertEquals(0, sample0.activePower().multiply(new BigDecimal("30"))
                        .divide(new BigDecimal("3600"), java.math.MathContext.DECIMAL128)
                        .compareTo(sample1.cumulativeKwh()));
        assertEquals(0, sample1.activePower().multiply(new BigDecimal("30"))
                        .divide(new BigDecimal("3600"), java.math.MathContext.DECIMAL128)
                        .add(sample1.cumulativeKwh()).compareTo(sample2.cumulativeKwh()));
        assertEquals(2L, orderedSmartMeter.get(1).sequenceNumber());
        assertTrue(firstAdapter.messages.stream().anyMatch(message -> message.payload() instanceof FieldReport));
        assertTrue(firstAdapter.messages.stream().filter(message -> message.payload() instanceof FieldReport)
                .allMatch(message -> message.sourceKind() == FIELD_TERMINAL));
    }

    @Test
    void deterministicFailureSelectorProducesAmbiguousTimeoutWithoutRetryOrFalseAck() throws Exception {
        FailureSelector selector = new FailureSelector(SMART_METER, new EntityId("SM-1"), 2);
        SimulationRunConfiguration configuration = configuration("failure-run", Profile.FAILURE_INJECTION,
                Map.of(selector, TransportResult.Outcome.TIMED_OUT));
        CapturingAdapter adapter = new CapturingAdapter(Map.of());

        RunManifest manifest = execute(configuration, topology(), adapter);

        assertEquals(RunManifest.Status.COMPLETED_WITH_FAILURES, manifest.status());
        assertEquals(1, manifest.transport().timedOut());
        assertEquals(8, manifest.transport().acknowledged());
        assertEquals(9, manifest.transport().totalAttempts());
        assertEquals(4, manifest.transport().byDevice().size());
        assertEquals(9, manifest.generatedMessages());
        assertEquals(0, manifest.notOfferedMessages());
        assertEquals(8, adapter.messages.size(), "only pass-through messages reach the adapter");
        assertEquals(1, adapter.closeCount.get());
        assertEquals(7, manifest.evictedAttemptRecords());
        assertEquals(2, manifest.retainedAttemptRecords());
    }

    @Test
    void scenarioAdjustedEnergyIsPreservedByReplayAndBurstExecution() throws Exception {
        TopologySnapshot topology = topology();
        CapturingAdapter replayAdapter = new CapturingAdapter(Map.of());
        CapturingAdapter burstAdapter = new CapturingAdapter(Map.of());
        RunManifest replay = SimulationRunExecutor.run(
                configuration("overload-replay", Profile.REPLAY, Map.of()), topology,
                T14SimulationRunExecutorTest::createOverloadStream,
                adapterId -> replayAdapter);
        RunManifest burst = SimulationRunExecutor.run(
                configuration("overload-burst", Profile.BURST, Map.of()), topology,
                T14SimulationRunExecutorTest::createOverloadStream,
                adapterId -> burstAdapter);

        List<TransportEnvelope> smartMeter = replayAdapter.messages.stream()
                .filter(message -> message.deviceId().equals(new EntityId("SM-1")))
                .sorted(java.util.Comparator.comparingLong(TransportEnvelope::sequenceNumber)).toList();
        TelemetryReading sample0 = (TelemetryReading) smartMeter.get(0).payload();
        TelemetryReading sample1 = (TelemetryReading) smartMeter.get(1).payload();
        TelemetryReading sample2 = (TelemetryReading) smartMeter.get(2).payload();
        BigDecimal intervalHours = BigDecimal.valueOf(30)
                .divide(BigDecimal.valueOf(3600), java.math.MathContext.DECIMAL128);
        BigDecimal expected = sample0.activePower().multiply(intervalHours, java.math.MathContext.DECIMAL128)
                .add(sample1.activePower().multiply(intervalHours, java.math.MathContext.DECIMAL128));

        assertEquals(0, sample2.cumulativeKwh().compareTo(expected));
        assertEquals(logicalPayloads(replayAdapter.messages), logicalPayloads(burstAdapter.messages));
        assertEquals(RunManifest.Status.COMPLETED, replay.status());
        assertEquals(RunManifest.Status.COMPLETED, burst.status());
    }

    @Test
    void integratedTopologyKeepsTypedNamespacesDistinctWhenIdsShareTheSameText() throws Exception {
        EntityId circuitId = new EntityId("C-typed");
        EntityId transformerId = new EntityId("T-typed");
        EntityId sharedDeviceId = new EntityId("shared-device");
        TopologySnapshot sharedTextTopology = new TopologySnapshot(
                List.of(new Circuit(circuitId)), List.of(new Transformer(transformerId, circuitId)),
                List.of(new SmartMeter(sharedDeviceId, transformerId)),
                List.of(new MacroMeter(sharedDeviceId, transformerId)), List.of());
        SimulationRunConfiguration configuration = new SimulationRunConfiguration(
                "typed-namespaces", Profile.REPLAY, 18L, Instant.parse("2026-01-01T00:00:00Z"),
                ZoneId.of("UTC"), Duration.ofSeconds(30), "", 1,
                TelemetryGenerator.ConsumerProfile.RESIDENTIAL, new DeviceCounts(1, 1, 0),
                new SimulationRunner.RunOptions(2, 0, Duration.ZERO, Duration.ofSeconds(2)),
                "test-loopback", 4, "empty-scenario", Map.of());
        CapturingAdapter adapter = new CapturingAdapter(Map.of());

        RunManifest result = SimulationRunExecutor.run(configuration, sharedTextTopology,
                (config, topology, device) -> {
                    GenerationRequest request = new GenerationRequest(config.seed(), config.simulatedStart(),
                            config.zoneId(), config.cadence(), config.sampleCount(), BigDecimal.ZERO, "NORMAL");
                    if (device.sourceKind() == SMART_METER) {
                        return new SimulationRunner.DeviceStream(sharedDeviceId, SMART_METER,
                                TelemetryGenerator.generateSmartMeter(topology, sharedDeviceId,
                                        config.consumerProfile(), request,
                                        context -> new Measurements(new BigDecimal("120"), new BigDecimal("2"))));
                    }
                    return new SimulationRunner.DeviceStream(sharedDeviceId, MACRO_METER,
                            TelemetryGenerator.generateMacroMeter(topology, sharedDeviceId, request,
                                    context -> new Measurements(new BigDecimal("120"), new BigDecimal("2"))));
                }, adapterId -> adapter);

        assertEquals(2, result.execution().dispatchedDeviceStreams());
        assertEquals(2, adapter.messages.size());
        assertEquals(Set.of(SMART_METER, MACRO_METER), adapter.messages.stream()
                .map(TransportEnvelope::sourceKind).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, adapter.messages.stream().map(TransportEnvelope::messageId).distinct().count());
    }

    @Test
    void rejectsTopologyCountMismatchBeforeSelectingOrOpeningTransport() {
        AtomicBoolean adapterSelected = new AtomicBoolean();
        SimulationRunConfiguration mismatch = configuration("bad-count", Profile.REPLAY, Map.of());

        assertThrows(IllegalArgumentException.class, () -> SimulationRunExecutor.run(
                mismatch,
                new TopologySnapshot(List.of(new Circuit(new EntityId("C-1"))), List.of(), List.of(), List.of(), List.of()),
                (config, topology, device) -> { throw new AssertionError("no streams expected"); },
                adapterId -> {
                    adapterSelected.set(true);
                    return new CapturingAdapter(Map.of());
                }));

        assertTrue(!adapterSelected.get());
    }

    @Test
    void generatesFreshRunIdentifiersWithoutChangingSeed() {
        assertNotEquals(SimulationRunConfiguration.newRunId(), SimulationRunConfiguration.newRunId());
        SimulationRunConfiguration first = configuration("explicit-a", Profile.REPLAY, Map.of());
        SimulationRunConfiguration second = configuration("explicit-b", Profile.REPLAY, Map.of());
        assertEquals(first.seed(), second.seed());
    }

    @Test
    void cancellationClosesSelectedAdapterAndPreservesInterruptWithoutReturningACompletedManifest() throws Exception {
        CountDownLatch sending = new CountDownLatch(1);
        AtomicInteger closeCount = new AtomicInteger();
        AtomicBoolean propagatedInterrupt = new AtomicBoolean();
        AtomicReference<SimulationRunner.SimulationCancellationException> cancellation = new AtomicReference<>();
        Thread coordinator = new Thread(() -> {
            try {
                SimulationRunExecutor.run(configuration("cancel-run", Profile.REPLAY, Map.of()), topology(),
                        (config, inventory, device) -> {
                            if (device.sourceKind() == FIELD_TERMINAL) {
                                Iterator<FieldReport> one = List.of(FieldReport.fromTopology(inventory,
                                        device.deviceId(), FieldReport.ReportKind.TRANSFORMER_OVERLOADED,
                                        new EntityId("TR-1"), config.simulatedStart())).iterator();
                                return new SimulationRunner.DeviceStream(device.deviceId(), device.sourceKind(), one);
                            }
                            Iterator<TelemetryReading> one = List.of(new TelemetryReading(
                                    device.deviceId(), new EntityId("TR-1"), "2026-01-01 00:00:00",
                                    new BigDecimal("120"), BigDecimal.ONE, BigDecimal.ZERO, "SYNTHETIC"))
                                    .iterator();
                            return new SimulationRunner.DeviceStream(device.deviceId(), device.sourceKind(), one);
                        }, adapterId -> new TransportAdapter() {
                            @Override
                            public TransportResult send(TransportEnvelope message) {
                                sending.countDown();
                                try {
                                    new CountDownLatch(1).await();
                                } catch (InterruptedException interrupted) {
                                    Thread.currentThread().interrupt();
                                    return TransportResult.timedOut(
                                            message.messageId(), "interrupted transport result is unknown");
                                }
                                return TransportResult.acknowledged(
                                        message.messageId(), "SYNTHETIC_RECEIVED", "local-test", "");
                            }

                            @Override
                            public void close() {
                                closeCount.incrementAndGet();
                            }
                        });
            } catch (InterruptedException expected) {
                if (expected instanceof SimulationRunner.SimulationCancellationException enriched) {
                    cancellation.set(enriched);
                }
                propagatedInterrupt.set(Thread.currentThread().isInterrupted());
            }
        }, "t14-cancellation-test");

        coordinator.start();
        assertTrue(sending.await(2, TimeUnit.SECONDS), "worker should reach the adapter before cancellation");
        coordinator.interrupt();
        coordinator.join(2_000);

        assertTrue(!coordinator.isAlive(), "coordinator should finish after bounded cancellation");
        assertEquals(1, closeCount.get());
        assertTrue(propagatedInterrupt.get());
        assertTrue(cancellation.get() != null, "cancellation must expose immutable partial accounting");
        assertTrue(cancellation.get().snapshot().plannedMessages().isEmpty(),
                "the uncreated tail of a lazy topology source has unknown cardinality");
        assertTrue(cancellation.get().snapshot().intentionallySuppressedMessages().isEmpty(),
                "unknown future scenario sources are not counted by consuming them");
        var transport = cancellation.get().snapshot().transport().orElseThrow();
        assertTrue(transport.attemptsStarted() > 0);
        assertEquals(0, transport.outcomes().acknowledged(), "an interrupted invocation is not an ACK");
        assertEquals(transport.attemptsStarted(), transport.outcomes().totalAttempts()
                + transport.inFlightOrUnknownAttempts());
        assertTrue(Thread.getAllStackTraces().keySet().stream()
                .filter(thread -> thread.getName().startsWith("p2-simulator-worker-"))
                .noneMatch(Thread::isAlive), "cooperative callbacks leave no runner-owned worker threads");
    }

    private static RunManifest execute(
            SimulationRunConfiguration configuration, TopologySnapshot topology, CapturingAdapter adapter)
            throws InterruptedException {
        return SimulationRunExecutor.run(configuration, topology,
                T14SimulationRunExecutorTest::createStream,
                selectedId -> {
                    assertEquals("test-loopback", selectedId);
                    return adapter;
                });
    }

    private static SimulationRunner.DeviceStream createStream(
            SimulationRunConfiguration configuration,
            TopologySnapshot topology,
            SimulationRunExecutor.DeviceReference device) {
        GenerationRequest request = new GenerationRequest(configuration.seed(), configuration.simulatedStart(),
                configuration.zoneId(), configuration.cadence(), configuration.sampleCount(), BigDecimal.ZERO,
                "SYNTHETIC_NORMAL");
        if (device.sourceKind() == SMART_METER) {
            var plan = new CriticalScenarioPlan(configuration.sampleCount(),
                    List.of(CriticalTelemetryScenario.tamper(1, "SYNTHETIC_TAMPER")));
            Iterator<TelemetryReading> readings = edu.icesi.smartgrid.ami.simulador.scenario.ScenarioTelemetryGenerator
                    .generateSmartMeter(topology, device.deviceId(), configuration.consumerProfile(), request,
                            context -> new Measurements(new BigDecimal("120"),
                                    BigDecimal.valueOf(Math.floorMod(context.sampleSeed(), 1000), 3)), plan);
            return new SimulationRunner.DeviceStream(device.deviceId(), device.sourceKind(), readings);
        }
        if (device.sourceKind() == MACRO_METER) {
            Iterator<TelemetryReading> readings = TelemetryGenerator.generateMacroMeter(
                    topology, device.deviceId(), request,
                    context -> new Measurements(new BigDecimal("120"), new BigDecimal("5")));
            return new SimulationRunner.DeviceStream(device.deviceId(), device.sourceKind(), readings);
        }
        Iterator<FieldReport> reports = FieldReportGenerator.generate(topology, device.deviceId(), List.of(
                new FieldReportGenerator.ScheduledReport(FieldReport.ReportKind.TRANSFORMER_OVERLOADED,
                        new EntityId("TR-1"), configuration.simulatedStart())));
        return new SimulationRunner.DeviceStream(device.deviceId(), FIELD_TERMINAL, reports);
    }

    private static SimulationRunner.DeviceStream createOverloadStream(
            SimulationRunConfiguration configuration,
            TopologySnapshot topology,
            SimulationRunExecutor.DeviceReference device) {
        GenerationRequest request = new GenerationRequest(configuration.seed(), configuration.simulatedStart(),
                configuration.zoneId(), configuration.cadence(), configuration.sampleCount(), BigDecimal.ZERO,
                "SYNTHETIC_NORMAL");
        if (device.sourceKind() == SMART_METER) {
            List<CriticalTelemetryScenario> events = device.deviceId().equals(new EntityId("SM-1"))
                    ? List.of(CriticalTelemetryScenario.overload(1, "SYNTHETIC_OVERLOAD",
                            new BigDecimal("5"), new BigDecimal("8")))
                    : List.of();
            Iterator<TelemetryReading> readings = edu.icesi.smartgrid.ami.simulador.scenario.ScenarioTelemetryGenerator
                    .generateSmartMeter(topology, device.deviceId(), configuration.consumerProfile(), request,
                            context -> new Measurements(new BigDecimal("120"), new BigDecimal("2")),
                            new CriticalScenarioPlan(configuration.sampleCount(), events));
            return new SimulationRunner.DeviceStream(device.deviceId(), device.sourceKind(), readings);
        }
        if (device.sourceKind() == MACRO_METER) {
            return new SimulationRunner.DeviceStream(device.deviceId(), MACRO_METER,
                    TelemetryGenerator.generateMacroMeter(topology, device.deviceId(), request,
                            context -> new Measurements(new BigDecimal("120"), new BigDecimal("2"))));
        }
        Iterator<FieldReport> reports = FieldReportGenerator.generate(topology, device.deviceId(), List.of(
                new FieldReportGenerator.ScheduledReport(FieldReport.ReportKind.TRANSFORMER_OVERLOADED,
                        new EntityId("TR-1"), configuration.simulatedStart())));
        return new SimulationRunner.DeviceStream(device.deviceId(), FIELD_TERMINAL, reports);
    }

    private static Map<String, List<Object>> logicalPayloads(List<TransportEnvelope> messages) {
        Map<String, List<Object>> ordered = new HashMap<>();
        messages.stream().sorted(java.util.Comparator.comparing(TransportEnvelope::deviceId)
                        .thenComparingLong(TransportEnvelope::sequenceNumber))
                .forEach(message -> ordered.computeIfAbsent(message.deviceId().value(), ignored -> new ArrayList<>())
                        .add(message.payload()));
        return ordered;
    }

    private static TopologySnapshot topology() {
        EntityId circuitId = new EntityId("C-1");
        EntityId transformerId = new EntityId("TR-1");
        return new TopologySnapshot(List.of(new Circuit(circuitId)), List.of(new Transformer(transformerId, circuitId)),
                List.of(new SmartMeter(new EntityId("SM-1"), transformerId),
                        new SmartMeter(new EntityId("SM-2"), transformerId)),
                List.of(new MacroMeter(new EntityId("MM-1"), transformerId)),
                List.of(new FieldTerminal(new EntityId("FT-1"))));
    }

    private static SimulationRunConfiguration configuration(
            String runId, Profile profile, Map<FailureSelector, TransportResult.Outcome> injectedFailures) {
        Duration wallPacing = profile == Profile.BURST ? Duration.ZERO : Duration.ZERO;
        return new SimulationRunConfiguration(runId, profile, 71L, Instant.parse("2026-01-01T00:00:00Z"),
                ZoneId.of("UTC"), Duration.ofSeconds(30), "", 3, TelemetryGenerator.ConsumerProfile.RESIDENTIAL,
                new DeviceCounts(2, 1, 1), new SimulationRunner.RunOptions(2, 1, wallPacing, Duration.ofSeconds(2)),
                "test-loopback", 2, "synthetic-tamper-v1", injectedFailures);
    }

    private static final class CapturingAdapter implements TransportAdapter {
        private final Map<String, TransportResult.Outcome> overrides;
        private final List<TransportEnvelope> messages = new CopyOnWriteArrayList<>();
        private final AtomicInteger closeCount = new AtomicInteger();

        private CapturingAdapter(Map<String, TransportResult.Outcome> overrides) {
            this.overrides = Map.copyOf(overrides);
        }

        @Override
        public TransportResult send(TransportEnvelope message) {
            messages.add(message);
            TransportResult.Outcome override = overrides.get(message.messageId());
            if (override == TransportResult.Outcome.TIMED_OUT) {
                return TransportResult.timedOut(message.messageId(), "test timeout");
            }
            return TransportResult.acknowledged(message.messageId(), "SYNTHETIC_RECEIVED", "local-test", "");
        }

        @Override
        public void close() {
            closeCount.incrementAndGet();
        }
    }
}
