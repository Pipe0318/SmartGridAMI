package edu.icesi.smartgrid.ami.simulador.contractproposal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ami.p2contractproposalv1.AcknowledgementLevel;
import ami.p2contractproposalv1.AffectedAssetKind;
import ami.p2contractproposalv1.FieldReport;
import ami.p2contractproposalv1.FieldReportEnvelope;
import ami.p2contractproposalv1.FieldReportKind;
import ami.p2contractproposalv1.IIngresoReportesCampoPrx;
import ami.p2contractproposalv1.IIngresoReportesCampo;
import ami.p2contractproposalv1.IRecepcionDatagramas;
import ami.p2contractproposalv1.IRecepcionDatagramasPrx;
import ami.p2contractproposalv1.IngestionReceipt;
import ami.p2contractproposalv1.MessageMetadata;
import ami.p2contractproposalv1.R12Telemetry;
import ami.p2contractproposalv1.ReceiptStatus;
import ami.p2contractproposalv1.SourceKind;
import ami.p2contractproposalv1.TelemetryEnvelope;
import ami.p2contractproposalv1.TelemetryEventCode;
import com.zeroc.Ice.Communicator;
import com.zeroc.Ice.ConnectFailedException;
import com.zeroc.Ice.Current;
import com.zeroc.Ice.InitializationData;
import com.zeroc.Ice.InvocationTimeoutException;
import com.zeroc.Ice.ObjectAdapter;
import com.zeroc.Ice.ObjectPrx;
import com.zeroc.Ice.Properties;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReportGenerator;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.transport.BoundedAttemptRegistry;
import edu.icesi.smartgrid.ami.simulador.transport.IceClientConfiguration;
import edu.icesi.smartgrid.ami.simulador.transport.ProvisionalIceTransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.TransportResult;
import edu.icesi.smartgrid.ami.simulador.transport.TransportEnvelope;
import edu.icesi.smartgrid.ami.simulador.transport.TransportEmissionHandler;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Real loopback integration tests for the unapproved, test-only Slice proposal. */
class IceContractIT {
    private TestIceServer server;

    @BeforeEach
    void startTestIceServer() {
        server = new TestIceServer();
    }

    @AfterEach
    void stopTestIceServer() {
        if (server != null) {
            server.close();
            server = null;
        }
    }

    @Test
    void sendsEveryCandidateTelemetryEventAndPreservesAllR12AndCorrelationFields() {
        List<TelemetryEventCode> events = List.of(
                TelemetryEventCode.Normal,
                TelemetryEventCode.VoltageDrop,
                TelemetryEventCode.Overload,
                TelemetryEventCode.LastGasp,
                TelemetryEventCode.Tamper,
                TelemetryEventCode.Overvoltage,
                TelemetryEventCode.PowerOutage);
        List<TelemetryEnvelope> expected = new ArrayList<>();

        for (int i = 0; i < events.size(); i++) {
            SourceKind source = (i % 2 == 0) ? SourceKind.SmartMeter : SourceKind.MacroMeter;
            TelemetryEnvelope message = telemetry(i + 1, source, events.get(i));
            expected.add(message);

            IngestionReceipt receipt = server.telemetryProxy.receiveTelemetry(message);
            assertEquals(message.metadata.messageId, receipt.messageId);
            assertEquals(ReceiptStatus.Accepted, receipt.status);
            assertEquals(AcknowledgementLevel.Persisted, receipt.acknowledgementLevel);
            assertEquals("", receipt.reasonCode);
        }

        assertEquals(expected, server.telemetryServant.receivedMessages());
        assertEquals(events.size(), server.telemetryServant.remoteDispatchCount());
        assertTrue(server.telemetryServant.allCallsHadNetworkConnection(),
                "Current.con proves calls crossed the loopback transport");
        assertFalse(server.telemetryProxy.ice_isCollocationOptimized());
        assertTrue(server.telemetryProxy.ice_getEndpoints().length > 0);
    }

    @Test
    void sendsIndependentFieldReportsAndPreservesAllReportAndCorrelationFields() {
        List<FieldReportKind> kinds = List.of(
                FieldReportKind.PrimaryFuseBlown,
                FieldReportKind.DielectricOilDegradation,
                FieldReportKind.ServiceConnectionTampering,
                FieldReportKind.TransformerOverloaded);
        List<FieldReportEnvelope> expected = new ArrayList<>();

        for (int i = 0; i < kinds.size(); i++) {
            FieldReportEnvelope report = fieldReport(i + 1, kinds.get(i));
            expected.add(report);

            IngestionReceipt receipt = server.fieldReportProxy.receiveFieldReport(report);
            assertEquals(report.metadata.messageId, receipt.messageId);
            assertEquals(ReceiptStatus.Accepted, receipt.status);
            assertEquals(AcknowledgementLevel.Validated, receipt.acknowledgementLevel);
        }

        assertEquals(expected, server.fieldReportServant.receivedMessages());
        assertEquals(kinds.size(), server.fieldReportServant.remoteDispatchCount());
        assertTrue(server.fieldReportServant.allCallsHadNetworkConnection());
        assertTrue(server.telemetryServant.receivedMessages().isEmpty(),
                "Field reports must not be routed through R12 telemetry");
    }

    @Test
    void returnsProvisionalDuplicateRejectedAndRetryableReceiptsWithCorrelationId() {
        TelemetryEnvelope message = telemetry(41, SourceKind.SmartMeter, TelemetryEventCode.Tamper);

        server.telemetryServant.respondNext(
                ReceiptStatus.Duplicate, AcknowledgementLevel.Persisted, "");
        IngestionReceipt duplicate = server.telemetryProxy.receiveTelemetry(message);
        assertEquals(message.metadata.messageId, duplicate.messageId);
        assertEquals(ReceiptStatus.Duplicate, duplicate.status);
        assertEquals(AcknowledgementLevel.Persisted, duplicate.acknowledgementLevel);

        server.telemetryServant.respondNext(
                ReceiptStatus.Rejected, AcknowledgementLevel.Validated, "INVALID_EVENT");
        IngestionReceipt rejected = server.telemetryProxy.receiveTelemetry(message);
        assertEquals(message.metadata.messageId, rejected.messageId);
        assertEquals(ReceiptStatus.Rejected, rejected.status);
        assertEquals("INVALID_EVENT", rejected.reasonCode);

        server.telemetryServant.respondNext(
                ReceiptStatus.RetryableFailure, AcknowledgementLevel.None, "TEMPORARY_UNAVAILABLE");
        IngestionReceipt retryable = server.telemetryProxy.receiveTelemetry(message);
        assertEquals(message.metadata.messageId, retryable.messageId);
        assertEquals(ReceiptStatus.RetryableFailure, retryable.status);
        assertEquals(AcknowledgementLevel.None, retryable.acknowledgementLevel);
    }

    @Test
    void reportsServerUnavailableInsteadOfReturningAnIngestionReceipt() {
        TelemetryEnvelope message = telemetry(51, SourceKind.SmartMeter, TelemetryEventCode.Normal);
        server.stopServer();

        assertThrows(ConnectFailedException.class,
                () -> server.telemetryProxy.receiveTelemetry(message));
    }

    @Test
    void reportsInvocationTimeoutWhenRemoteServantDoesNotReplyInTime() throws Exception {
        DispatchGate gate = server.telemetryServant.blockNext(1);
        ExecutorService invocationThread = Executors.newSingleThreadExecutor();
        try {
            IRecepcionDatagramasPrx shortTimeout = server.telemetryProxy.ice_invocationTimeout(250);
            Future<IngestionReceipt> pending = invocationThread.submit(
                    () -> shortTimeout.receiveTelemetry(
                            telemetry(61, SourceKind.SmartMeter, TelemetryEventCode.LastGasp)));

            assertTrue(gate.arrived.await(3, TimeUnit.SECONDS), "request reached the remote servant");
            ExecutionException failure = assertThrows(
                    ExecutionException.class, () -> pending.get(3, TimeUnit.SECONDS));
            assertTrue(failure.getCause() instanceof InvocationTimeoutException,
                    "expected Ice invocation timeout but got " + failure.getCause());
            assertEquals(1, server.telemetryServant.remoteDispatchCount());
        } finally {
            gate.release.countDown();
            invocationThread.shutdownNow();
            assertTrue(invocationThread.awaitTermination(3, TimeUnit.SECONDS));
        }
    }

    @Test
    void transmitsControlledConcurrentRequestsAndClosesExecutor() throws Exception {
        int concurrentCalls = 4;
        DispatchGate gate = server.telemetryServant.blockNext(concurrentCalls);
        ExecutorService senders = Executors.newFixedThreadPool(concurrentCalls);
        List<Future<IngestionReceipt>> receipts = new ArrayList<>();
        try {
            for (int i = 0; i < concurrentCalls; i++) {
                final int sequence = 71 + i;
                receipts.add(senders.submit(() -> server.telemetryProxy.receiveTelemetry(
                        telemetry(sequence, SourceKind.SmartMeter, TelemetryEventCode.Normal))));
            }

            assertTrue(gate.arrived.await(3, TimeUnit.SECONDS),
                    "server should dispatch all controlled requests concurrently");
            gate.release.countDown();
            for (Future<IngestionReceipt> receipt : receipts) {
                assertEquals(ReceiptStatus.Accepted, receipt.get(3, TimeUnit.SECONDS).status);
            }
        } finally {
            gate.release.countDown();
            senders.shutdownNow();
            assertTrue(senders.awaitTermination(3, TimeUnit.SECONDS));
        }

        assertEquals(concurrentCalls, server.telemetryServant.receivedMessages().size());
        assertTrue(server.telemetryServant.maximumConcurrentDispatches() > 1,
                "this is a bounded concurrency correctness check, not a performance benchmark");
        assertTrue(server.telemetryServant.allCallsHadNetworkConnection());
    }

    @Test
    void t13RoutesRunnerTelemetryAndFieldReportsThroughSeparateLoopbackProxies() throws Exception {
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(2)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(8);
        EntityId smartId = new EntityId("SM-T13");
        EntityId macroId = new EntityId("MM-T13");
        EntityId transformerId = new EntityId("TR-1");
        EntityId terminalId = new EntityId("FT-1");
        TelemetryReading smartReading = reading(smartId, transformerId, "2026-01-01 00:00:00", "Normal");
        TelemetryReading macroReading = reading(macroId, transformerId, "2026-01-01 00:00:00", "VoltageDrop");
        ami.p2contractproposalv1.SourceKind expectedSmartSource = SourceKind.SmartMeter;
        ami.p2contractproposalv1.SourceKind expectedMacroSource = SourceKind.MacroMeter;

        SimulationRunner.RunSummary summary;
        try (TransportEmissionHandler handler = new TransportEmissionHandler("t13-run", adapter, attempts)) {
            List<SimulationRunner.DeviceStream> streams = List.of(
                    new SimulationRunner.DeviceStream(smartId,
                            edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.SMART_METER,
                            List.of(smartReading).iterator()),
                    new SimulationRunner.DeviceStream(macroId,
                            edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.MACRO_METER,
                            List.of(macroReading).iterator()),
                    new SimulationRunner.DeviceStream(terminalId,
                            edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.FIELD_TERMINAL,
                            fieldReportIterator(terminalId)));
            summary = SimulationRunner.run(streams.iterator(), runOptions(3), handler);
        }

        assertTrue(adapter.isClosed(), "the handler closes its owned Ice communicator");
        assertEquals(3, summary.completedEmissions());
        assertEquals(0, summary.failedEmissions());
        assertEquals(3, attempts.snapshot().size());
        List<TelemetryEnvelope> telemetry = server.telemetryServant.receivedMessages();
        assertEquals(2, telemetry.size());
        TelemetryEnvelope smart = telemetry.stream()
                .filter(value -> value.payload.meterId.equals("SM-T13")).findFirst().orElseThrow();
        TelemetryEnvelope macro = telemetry.stream()
                .filter(value -> value.payload.meterId.equals("MM-T13")).findFirst().orElseThrow();
        assertEquals(expectedSmartSource, smart.metadata.sourceKind);
        assertEquals(expectedMacroSource, macro.metadata.sourceKind);
        assertEquals("t13-run", smart.metadata.runId);
        assertEquals(1L, smart.metadata.sequenceNumber);
        assertEquals(1L, macro.metadata.sequenceNumber);
        assertEquals(smart.metadata.messageId, attempts.snapshot().stream()
                .filter(attempt -> attempt.message().deviceId().equals(smartId))
                .findFirst().orElseThrow().message().messageId());
        assertTrue(smart.metadata.messageId.startsWith("p2-local:"));
        assertEquals("SM-T13", smart.payload.meterId);
        assertEquals("TR-1", smart.payload.transformerId);
        assertEquals("2026-01-01 00:00:00", smart.payload.timestamp);
        assertEquals(120.125, smart.payload.voltageRms, 0.0);
        assertEquals(1.25, smart.payload.activePower, 0.0);
        assertEquals(8.375, smart.payload.cumulativeKwh, 0.0);
        assertEquals(TelemetryEventCode.Normal, smart.payload.eventCode);
        assertEquals(TelemetryEventCode.VoltageDrop, macro.payload.eventCode);
        assertTrue(server.telemetryServant.allCallsHadNetworkConnection());

        assertEquals(1, server.fieldReportServant.receivedMessages().size());
        FieldReportEnvelope receivedReport = server.fieldReportServant.receivedMessages().getFirst();
        assertEquals("FT-1", receivedReport.payload.terminalId);
        assertEquals(AffectedAssetKind.Transformer, receivedReport.payload.affectedAssetKind);
        assertEquals("TR-1", receivedReport.payload.affectedAssetId);
        assertEquals(FieldReportKind.TransformerOverloaded, receivedReport.payload.reportKind);
        assertEquals("2026-01-01 00:00:00", receivedReport.payload.reportedAt);
        assertEquals(SourceKind.FieldTerminal, receivedReport.metadata.sourceKind);
        assertEquals("t13-run", receivedReport.metadata.runId);
        assertEquals(1L, receivedReport.metadata.sequenceNumber);
        assertTrue(receivedReport.metadata.messageId.startsWith("p2-local:"));
        assertTrue(server.fieldReportServant.allCallsHadNetworkConnection());
        assertTrue(server.telemetryServant.receivedMessages().size() == 2,
                "field report traffic must remain off the R12 telemetry operation");
    }

    @Test
    void t13KeepsConcurrentDeviceSequenceAndCorrelatesEveryLoopbackResponse() throws Exception {
        DispatchGate gate = server.telemetryServant.blockNext(2);
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(2)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(8);
        List<SimulationRunner.DeviceStream> streams = List.of(
                meterStream("SM-A", "TR-A"), meterStream("SM-B", "TR-B"), meterStream("SM-C", "TR-C"));

        try (ExecutorService coordinator = Executors.newSingleThreadExecutor();
                TransportEmissionHandler handler = new TransportEmissionHandler("concurrent-run", adapter, attempts)) {
            Future<SimulationRunner.RunSummary> running = coordinator.submit(() ->
                    SimulationRunner.run(streams.iterator(), runOptions(2, 1), handler));
            assertTrue(gate.arrived.await(3, TimeUnit.SECONDS),
                    "two T12 workers should arrive at the separate loopback servant concurrently");
            gate.release.countDown();
            SimulationRunner.RunSummary summary = running.get(3, TimeUnit.SECONDS);
            assertEquals(6, summary.completedEmissions());
            assertEquals(0, summary.failedEmissions());
            assertEquals(3, summary.peakOutstandingStreams());
            assertTrue(summary.peakPendingStreams() <= 1);
        } finally {
            gate.release.countDown();
        }

        Map<String, List<Long>> sequencesByMeter = server.telemetryServant.receivedMessages().stream()
                .collect(Collectors.groupingBy(message -> message.payload.meterId,
                        Collectors.mapping(message -> message.metadata.sequenceNumber, Collectors.toList())));
        assertEquals(List.of(1L, 2L), sequencesByMeter.get("SM-A").stream().sorted().toList());
        assertEquals(List.of(1L, 2L), sequencesByMeter.get("SM-B").stream().sorted().toList());
        assertEquals(List.of(1L, 2L), sequencesByMeter.get("SM-C").stream().sorted().toList());
        assertEquals(6, attempts.snapshot().size());
        assertTrue(attempts.snapshot().stream().allMatch(attempt ->
                attempt.result().outcome() == TransportResult.Outcome.ACKNOWLEDGED
                        && attempt.message().messageId().equals(attempt.result().messageId())));
        assertTrue(server.telemetryServant.maximumConcurrentDispatches() > 1);
        assertTrue(server.telemetryServant.allCallsHadNetworkConnection());
    }

    @Test
    void t13ClassifiesLoopbackTimeoutAsAmbiguousWithoutRetryOrFalseRejection() throws Exception {
        DispatchGate gate = server.telemetryServant.blockNext(1);
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofMillis(250)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);

        try (TransportEmissionHandler handler = new TransportEmissionHandler("timeout-run", adapter, attempts)) {
            SimulationRunner.RunSummary summary = runOne(handler, "SM-TIMEOUT", "TR-1");
            assertTrue(gate.arrived.await(3, TimeUnit.SECONDS), "the server received the timed-out invocation");
            assertEquals(1, summary.failedEmissions());
            assertEquals(1, server.telemetryServant.remoteDispatchCount());
        } finally {
            gate.release.countDown();
        }

        assertEquals(1, attempts.snapshot().size(), "one attempt; no unapproved retry");
        assertEquals(TransportResult.Outcome.TIMED_OUT, attempts.snapshot().getFirst().result().outcome());
        assertTrue(attempts.snapshot().getFirst().result().remoteStatus().isEmpty());
    }

    @Test
    void t13PreservesExplicitNegativeReceiptAndDoesNotRetry() throws Exception {
        server.telemetryServant.respondNext(
                ReceiptStatus.Rejected, AcknowledgementLevel.Validated, "PROVISIONAL-REJECT");
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(2)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);

        try (TransportEmissionHandler handler = new TransportEmissionHandler("reject-run", adapter, attempts)) {
            SimulationRunner.RunSummary summary = runOne(handler, "SM-REJECT", "TR-1");
            assertEquals(1, summary.failedEmissions());
        }

        assertEquals(1, server.telemetryServant.remoteDispatchCount());
        assertEquals(1, attempts.snapshot().size());
        assertEquals(TransportResult.Outcome.REJECTED, attempts.snapshot().getFirst().result().outcome());
        assertEquals("Rejected", attempts.snapshot().getFirst().result().remoteStatus().orElseThrow());
        assertEquals("PROVISIONAL-REJECT", attempts.snapshot().getFirst().result().reasonCode().orElseThrow());
    }

    @Test
    void t13DoesNotConfirmReceiptWithoutAcknowledgementEvidence() throws Exception {
        server.telemetryServant.respondNext(
                ReceiptStatus.Accepted, AcknowledgementLevel.None, "");
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(2)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);

        try (TransportEmissionHandler handler = new TransportEmissionHandler("no-ack-run", adapter, attempts)) {
            SimulationRunner.RunSummary summary = runOne(handler, "SM-NO-ACK", "TR-1");
            assertEquals(1, summary.failedEmissions());
        }

        assertEquals(1, server.telemetryServant.remoteDispatchCount());
        assertEquals(TransportResult.Outcome.UNCLASSIFIED_RESPONSE,
                attempts.snapshot().getFirst().result().outcome());
    }

    @Test
    void t13RejectsReceiptCorrelatedToDifferentMessage() throws Exception {
        server.telemetryServant.respondNextWithMessageId(
                "different-correlation", ReceiptStatus.Accepted, AcknowledgementLevel.Received, "");
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(2)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);

        try (TransportEmissionHandler handler = new TransportEmissionHandler("wrong-id-run", adapter, attempts)) {
            SimulationRunner.RunSummary summary = runOne(handler, "SM-WRONG-ID", "TR-1");
            assertEquals(1, summary.failedEmissions());
        }

        assertEquals(1, server.telemetryServant.remoteDispatchCount());
        assertEquals(TransportResult.Outcome.PROTOCOL_ERROR,
                attempts.snapshot().getFirst().result().outcome());
    }

    @Test
    void t13ReportsUnavailableServerAsConnectionFailure() throws Exception {
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(1)));
        server.stopServer();
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);

        try (TransportEmissionHandler handler = new TransportEmissionHandler("offline-run", adapter, attempts)) {
            SimulationRunner.RunSummary summary = runOne(handler, "SM-OFFLINE", "TR-1");
            assertEquals(1, summary.failedEmissions());
        }

        assertEquals(1, attempts.snapshot().size());
        assertEquals(TransportResult.Outcome.CONNECTION_FAILED, attempts.snapshot().getFirst().result().outcome());
    }

    @Test
    void t13DoesNotInventAnEnumForUnknownCallerEventCodes() throws Exception {
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(1)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);

        try (TransportEmissionHandler handler = new TransportEmissionHandler("unknown-event-run", adapter, attempts)) {
            SimulationRunner.RunSummary summary = runOne(handler, "SM-UNKNOWN", "TR-1", "CALLER-EVENT");
            assertEquals(1, summary.failedEmissions());
        }

        assertTrue(server.telemetryServant.receivedMessages().isEmpty());
        assertEquals(TransportResult.Outcome.PROTOCOL_ERROR, attempts.snapshot().getFirst().result().outcome());
    }

    @Test
    void t13RejectsNonFiniteAndUnderflowingBigDecimalsBeforeNetworkDispatch() {
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofSeconds(1)));
        EntityId meter = new EntityId("SM-RANGE");
        EntityId transformer = new EntityId("TR-1");
        try (adapter) {
            TelemetryReading overflow = new TelemetryReading(meter, transformer, "2026-01-01 00:00:00",
                    BigDecimal.ONE, new BigDecimal("1E+10000"), BigDecimal.ZERO, "Normal");
            TransportResult overflowResult = adapter.send(new TransportEnvelope(
                    "range-run", "range-overflow", SimulationRunner.SourceKind.SMART_METER,
                    meter, 1, overflow));
            assertEquals(TransportResult.Outcome.PROTOCOL_ERROR, overflowResult.outcome());

            TelemetryReading underflow = new TelemetryReading(meter, transformer, "2026-01-01 00:00:00",
                    BigDecimal.ONE, new BigDecimal("1E-10000"), BigDecimal.ZERO, "Normal");
            TransportResult underflowResult = adapter.send(new TransportEnvelope(
                    "range-run", "range-underflow", SimulationRunner.SourceKind.SMART_METER,
                    meter, 2, underflow));
            assertEquals(TransportResult.Outcome.PROTOCOL_ERROR, underflowResult.outcome());
        }
        assertEquals(0, server.telemetryServant.remoteDispatchCount(),
                "values outside finite non-zero double range must be rejected before TCP dispatch");
    }

    @Test
    void t13CancellationWithBoundedInvocationTimeoutClosesClientCommunicator() throws Exception {
        DispatchGate gate = server.telemetryServant.blockNext(1);
        ProvisionalIceTransportAdapter adapter = ProvisionalIceTransportAdapter.connect(iceConfiguration(Duration.ofMillis(300)));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(4);
        TransportEmissionHandler handler = new TransportEmissionHandler("cancel-run", adapter, attempts);
        CountDownLatch coordinatorFinished = new CountDownLatch(1);
        AtomicBoolean interruptionRestored = new AtomicBoolean();
        AtomicReference<Throwable> unexpected = new AtomicReference<>();
        Thread coordinator = new Thread(() -> {
            try {
                runOne(handler, "SM-CANCEL", "TR-1");
                unexpected.set(new AssertionError("runner should propagate coordinator cancellation"));
            } catch (InterruptedException expected) {
                interruptionRestored.set(Thread.currentThread().isInterrupted());
            } catch (Throwable failure) {
                unexpected.set(failure);
            } finally {
                try {
                    handler.close();
                } catch (Throwable closeFailure) {
                    unexpected.compareAndSet(null, closeFailure);
                } finally {
                    coordinatorFinished.countDown();
                }
            }
        }, "t13-loopback-cancel-test");

        coordinator.start();
        try {
            assertTrue(gate.arrived.await(3, TimeUnit.SECONDS), "the slow server receives the request first");
            coordinator.interrupt();
            assertTrue(coordinatorFinished.await(3, TimeUnit.SECONDS),
                    "bounded Ice invocation and runner shutdown must finish after cancellation");
        } finally {
            gate.release.countDown();
            coordinator.interrupt();
            coordinator.join(3000);
        }

        assertTrue(!coordinator.isAlive(), "coordinator thread has terminated");
        assertTrue(adapter.isClosed(), "handler closes its owned Ice communicator on cancellation");
        assertTrue(interruptionRestored.get());
        assertEquals(null, unexpected.get());
        assertEquals(1, server.telemetryServant.remoteDispatchCount());
    }

    private IceClientConfiguration iceConfiguration(Duration timeout) {
        return new IceClientConfiguration(
                server.clientCommunicator.proxyToString(server.telemetryProxy),
                server.clientCommunicator.proxyToString(server.fieldReportProxy),
                timeout,
                ZoneId.of("UTC"));
    }

    private static SimulationRunner.RunSummary runOne(
            TransportEmissionHandler handler, String meterId, String transformerId) throws InterruptedException {
        return runOne(handler, meterId, transformerId, "Normal");
    }

    private static SimulationRunner.RunSummary runOne(
            TransportEmissionHandler handler, String meterId, String transformerId, String eventCode)
            throws InterruptedException {
        EntityId id = new EntityId(meterId);
        TelemetryReading reading = reading(id, new EntityId(transformerId), "2026-01-01 00:00:00", eventCode);
        List<SimulationRunner.DeviceStream> streams = List.of(new SimulationRunner.DeviceStream(
                id, edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.SMART_METER,
                List.of(reading).iterator()));
        return SimulationRunner.run(streams.iterator(), runOptions(1), handler);
    }

    private static SimulationRunner.DeviceStream meterStream(String meterId, String transformerId) {
        EntityId id = new EntityId(meterId);
        return new SimulationRunner.DeviceStream(id,
                edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind.SMART_METER,
                List.of(
                        reading(id, new EntityId(transformerId), "2026-01-01 00:00:00", "Normal"),
                        reading(id, new EntityId(transformerId), "2026-01-01 00:00:30", "Normal"))
                        .iterator());
    }

    private static TelemetryReading reading(EntityId meterId, EntityId transformerId, String timestamp, String eventCode) {
        return new TelemetryReading(meterId, transformerId, timestamp,
                new BigDecimal("120.125"), new BigDecimal("1.25"), new BigDecimal("8.375"), eventCode);
    }

    private static Iterator<edu.icesi.smartgrid.ami.simulador.scenario.FieldReport> fieldReportIterator(
            EntityId terminalId) {
        return FieldReportGenerator.generate(topology(), terminalId, List.of(
                new FieldReportGenerator.ScheduledReport(
                        edu.icesi.smartgrid.ami.simulador.scenario.FieldReport.ReportKind.TRANSFORMER_OVERLOADED,
                        new EntityId("TR-1"), Instant.parse("2026-01-01T00:00:00Z"))));
    }

    private static TopologySnapshot topology() {
        EntityId circuitId = new EntityId("C-1");
        EntityId transformerId = new EntityId("TR-1");
        return new TopologySnapshot(
                List.of(new Circuit(circuitId)),
                List.of(new Transformer(transformerId, circuitId)),
                List.of(new SmartMeter(new EntityId("SM-1"), transformerId)),
                List.of(new MacroMeter(new EntityId("MM-1"), transformerId)),
                List.of(new FieldTerminal(new EntityId("FT-1"))));
    }

    private static SimulationRunner.RunOptions runOptions(int concurrency) {
        return runOptions(concurrency, 0);
    }

    private static SimulationRunner.RunOptions runOptions(int concurrency, int pending) {
        return new SimulationRunner.RunOptions(concurrency, pending, Duration.ZERO, Duration.ofSeconds(2));
    }

    private static TelemetryEnvelope telemetry(
            int sequence, SourceKind sourceKind, TelemetryEventCode eventCode) {
        String meterId = (sourceKind == SourceKind.MacroMeter ? "MACRO-" : "SM-") + sequence;
        R12Telemetry payload = new R12Telemetry(
                meterId,
                "TR-" + sequence,
                "2026-01-15 15:00:00",
                119.125 + sequence,
                1.125 - sequence / 100.0,
                100.875 + sequence,
                eventCode);
        MessageMetadata metadata = new MessageMetadata(
                "it-run:" + meterId + ":" + sequence,
                "it-run",
                sourceKind,
                sequence);
        return new TelemetryEnvelope(payload, metadata);
    }

    private static FieldReportEnvelope fieldReport(int sequence, FieldReportKind kind) {
        AffectedAssetKind assetKind = switch (kind) {
            case PrimaryFuseBlown -> AffectedAssetKind.PrimaryFuse;
            case DielectricOilDegradation, TransformerOverloaded -> AffectedAssetKind.Transformer;
            case ServiceConnectionTampering -> AffectedAssetKind.ServiceConnection;
        };
        String assetId = switch (assetKind) {
            case PrimaryFuse -> "FUSE-" + sequence;
            case Transformer -> "TR-" + sequence;
            case ServiceConnection -> "SERVICE-" + sequence;
            case CircuitElement -> "ELEMENT-" + sequence;
        };
        FieldReport payload = new FieldReport(
                "FT-" + sequence,
                assetKind,
                assetId,
                "2026-01-15 16:20:00",
                kind);
        MessageMetadata metadata = new MessageMetadata(
                "it-run:FT-" + sequence + ":" + sequence,
                "it-run",
                SourceKind.FieldTerminal,
                sequence);
        return new FieldReportEnvelope(payload, metadata);
    }

    private static final class TestIceServer implements AutoCloseable {
        private static final String ADAPTER_NAME = "ContractProposalITAdapter";
        private static final String TELEMETRY_ID = "R12Receiver";
        private static final String FIELD_REPORT_ID = "FieldReportReceiver";

        private Communicator serverCommunicator;
        private Communicator clientCommunicator;
        private ObjectAdapter adapter;
        private final TelemetryServant telemetryServant = new TelemetryServant();
        private final FieldReportServant fieldReportServant = new FieldReportServant();
        private IRecepcionDatagramasPrx telemetryProxy;
        private IIngresoReportesCampoPrx fieldReportProxy;

        private TestIceServer() {
            try {
                Properties serverProperties = Util.createProperties();
                serverProperties.setProperty("Ice.ThreadPool.Server.Size", "4");
                serverProperties.setProperty("Ice.ThreadPool.Server.SizeMax", "4");
                serverProperties.setProperty("Ice.Warn.Connections", "0");
                serverCommunicator = initialize(serverProperties);

                adapter = serverCommunicator.createObjectAdapterWithEndpoints(
                        ADAPTER_NAME, "tcp -h 127.0.0.1 -p 0");
                ObjectPrx telemetryObject = adapter.add(
                        telemetryServant, Util.stringToIdentity(TELEMETRY_ID));
                ObjectPrx reportObject = adapter.add(
                        fieldReportServant, Util.stringToIdentity(FIELD_REPORT_ID));
                adapter.activate();

                String telemetryReference = serverCommunicator.proxyToString(telemetryObject);
                String reportReference = serverCommunicator.proxyToString(reportObject);
                if (telemetryReference.contains("-p 0") || reportReference.contains("-p 0")) {
                    throw new IllegalStateException("Ice did not publish an OS-assigned dynamic port");
                }

                Properties clientProperties = Util.createProperties();
                clientProperties.setProperty("Ice.Default.CollocationOptimized", "0");
                clientProperties.setProperty("Ice.Warn.Connections", "0");
                clientCommunicator = initialize(clientProperties);
                ObjectPrx telemetryBase = clientCommunicator.stringToProxy(telemetryReference)
                        .ice_collocationOptimized(false);
                ObjectPrx reportBase = clientCommunicator.stringToProxy(reportReference)
                        .ice_collocationOptimized(false);
                telemetryProxy = IRecepcionDatagramasPrx.checkedCast(telemetryBase);
                fieldReportProxy = IIngresoReportesCampoPrx.checkedCast(reportBase);
                assertNotNull(telemetryProxy, "telemetry proposal proxy cast");
                assertNotNull(fieldReportProxy, "field report proposal proxy cast");
                assertFalse(telemetryProxy.ice_isCollocationOptimized());
                assertFalse(fieldReportProxy.ice_isCollocationOptimized());
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        private static Communicator initialize(Properties properties) {
            InitializationData initialization = new InitializationData();
            initialization.properties = properties;
            return Util.initialize(initialization);
        }

        private void stopServer() {
            telemetryServant.releaseBlockedCalls();
            if (adapter != null) {
                adapter.deactivate();
                adapter.waitForDeactivate();
                adapter.destroy();
                adapter = null;
            }
            if (serverCommunicator != null) {
                serverCommunicator.destroy();
                serverCommunicator = null;
            }
        }

        @Override
        public void close() {
            telemetryServant.releaseBlockedCalls();
            try {
                stopServer();
            } finally {
                try {
                    if (clientCommunicator != null) {
                        clientCommunicator.destroy();
                        clientCommunicator = null;
                    }
                } finally {
                    if (serverCommunicator != null) {
                        serverCommunicator.destroy();
                        serverCommunicator = null;
                    }
                }
            }
        }
    }

    private static final class TelemetryServant implements IRecepcionDatagramas {
        private final List<TelemetryEnvelope> received = new CopyOnWriteArrayList<>();
        private final List<Boolean> networkDispatches = new CopyOnWriteArrayList<>();
        private final AtomicReference<ReceiptPlan> nextReceipt = new AtomicReference<>(
                new ReceiptPlan(null, ReceiptStatus.Accepted, AcknowledgementLevel.Persisted, ""));
        private final AtomicReference<DispatchGate> gate = new AtomicReference<>();
        private final AtomicInteger activeDispatches = new AtomicInteger();
        private final AtomicInteger maximumConcurrentDispatches = new AtomicInteger();

        @Override
        public IngestionReceipt receiveTelemetry(TelemetryEnvelope message, Current current) {
            int active = activeDispatches.incrementAndGet();
            maximumConcurrentDispatches.accumulateAndGet(active, Math::max);
            networkDispatches.add(current.con != null);
            try {
                DispatchGate dispatchGate = gate.get();
                if (dispatchGate != null) {
                    dispatchGate.arrived.countDown();
                    try {
                        if (!dispatchGate.release.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("controlled dispatch gate timed out");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("controlled dispatch interrupted", ex);
                    }
                }
                received.add(message.clone());
                ReceiptPlan plan = nextReceipt.getAndSet(
                        new ReceiptPlan(null, ReceiptStatus.Accepted, AcknowledgementLevel.Persisted, ""));
                return new IngestionReceipt(
                        plan.messageId() == null ? message.metadata.messageId : plan.messageId(),
                        plan.status(), plan.level(), plan.reasonCode());
            } finally {
                activeDispatches.decrementAndGet();
            }
        }

        List<TelemetryEnvelope> receivedMessages() {
            return List.copyOf(received);
        }

        int remoteDispatchCount() {
            return networkDispatches.size();
        }

        boolean allCallsHadNetworkConnection() {
            return !networkDispatches.isEmpty() && networkDispatches.stream().allMatch(Boolean::booleanValue);
        }

        int maximumConcurrentDispatches() {
            return maximumConcurrentDispatches.get();
        }

        void respondNext(ReceiptStatus status, AcknowledgementLevel level, String reasonCode) {
            nextReceipt.set(new ReceiptPlan(null, status, level, reasonCode));
        }

        void respondNextWithMessageId(
                String messageId, ReceiptStatus status, AcknowledgementLevel level, String reasonCode) {
            nextReceipt.set(new ReceiptPlan(messageId, status, level, reasonCode));
        }

        DispatchGate blockNext(int expectedConcurrentCalls) {
            DispatchGate next = new DispatchGate(expectedConcurrentCalls);
            gate.set(next);
            return next;
        }

        void releaseBlockedCalls() {
            DispatchGate current = gate.getAndSet(null);
            if (current != null) {
                current.release.countDown();
            }
        }
    }

    private static final class FieldReportServant implements IIngresoReportesCampo {
        private final List<FieldReportEnvelope> received = new CopyOnWriteArrayList<>();
        private final List<Boolean> networkDispatches = new CopyOnWriteArrayList<>();

        @Override
        public IngestionReceipt receiveFieldReport(FieldReportEnvelope report, Current current) {
            networkDispatches.add(current.con != null);
            received.add(report.clone());
            return new IngestionReceipt(
                    report.metadata.messageId,
                    ReceiptStatus.Accepted,
                    AcknowledgementLevel.Validated,
                    "");
        }

        List<FieldReportEnvelope> receivedMessages() {
            return List.copyOf(received);
        }

        int remoteDispatchCount() {
            return networkDispatches.size();
        }

        boolean allCallsHadNetworkConnection() {
            return !networkDispatches.isEmpty() && networkDispatches.stream().allMatch(Boolean::booleanValue);
        }
    }

    private record ReceiptPlan(
            String messageId, ReceiptStatus status, AcknowledgementLevel level, String reasonCode) {}

    private static final class DispatchGate {
        private final CountDownLatch arrived;
        private final CountDownLatch release = new CountDownLatch(1);

        private DispatchGate(int count) {
            arrived = new CountDownLatch(count);
        }
    }
}
