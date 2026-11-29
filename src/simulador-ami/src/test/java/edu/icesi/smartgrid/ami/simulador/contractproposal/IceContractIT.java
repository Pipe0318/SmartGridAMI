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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
                new ReceiptPlan(ReceiptStatus.Accepted, AcknowledgementLevel.Persisted, ""));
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
                        new ReceiptPlan(ReceiptStatus.Accepted, AcknowledgementLevel.Persisted, ""));
                return new IngestionReceipt(
                        message.metadata.messageId, plan.status(), plan.level(), plan.reasonCode());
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
            nextReceipt.set(new ReceiptPlan(status, level, reasonCode));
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

    private record ReceiptPlan(ReceiptStatus status, AcknowledgementLevel level, String reasonCode) {}

    private static final class DispatchGate {
        private final CountDownLatch arrived;
        private final CountDownLatch release = new CountDownLatch(1);

        private DispatchGate(int count) {
            arrived = new CountDownLatch(count);
        }
    }
}
