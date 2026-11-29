package edu.icesi.smartgrid.ami.simulador.transport;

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
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.Emission;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class TransportEmissionHandlerTest {
    @Test
    void derivesStableCorrelationAndOneBasedSequenceWithoutChangingPayload() {
        TelemetryReading reading = reading("SM-1", "TR-1");
        Emission emission = new Emission(new EntityId("SM-1"), SMART_METER, 0, reading);

        TransportEnvelope first = TransportEnvelope.fromEmission("run-1", emission);
        TransportEnvelope replay = TransportEnvelope.fromEmission("run-1", emission);
        TransportEnvelope nextRun = TransportEnvelope.fromEmission("run-2", emission);

        assertEquals(first, replay);
        assertNotEquals(first.messageId(), nextRun.messageId());
        assertEquals("run-1", first.runId());
        assertEquals(1L, first.sequenceNumber());
        assertEquals(reading, first.payload());
        assertEquals(SMART_METER, first.sourceKind());
    }

    @Test
    void routesAcknowledgedEmissionAndClosesOwnedAdapterOnce() throws Exception {
        StubAdapter adapter = new StubAdapter(message -> TransportResult.acknowledged(
                message.messageId(), "Accepted", "Received", ""));
        BoundedAttemptRegistry registry = new BoundedAttemptRegistry(4);
        TransportEmissionHandler handler = new TransportEmissionHandler("run-1", adapter, registry);

        handler.emit(emission("SM-1", SMART_METER, reading("SM-1", "TR-1")));
        handler.close();
        handler.close();

        assertEquals(1, adapter.sendCount.get());
        assertEquals(1, adapter.closeCount.get());
        assertEquals(1, registry.snapshot().size());
        AttemptRecord attempt = registry.snapshot().getFirst();
        assertEquals(1, attempt.attemptNumber());
        assertEquals(TransportResult.Outcome.ACKNOWLEDGED, attempt.result().outcome());
        assertEquals(Optional.of("Received"), attempt.result().acknowledgementStage());
        assertTrue(attempt.elapsedNanos() >= 0);
    }

    @Test
    void reportsDistinctRemoteRejectionTimeoutConnectionAndUnclassifiedReceiptWithoutRetry() {
        assertSingleFailure(TransportResult.Outcome.REJECTED,
                message -> TransportResult.rejected(message.messageId(), "Rejected", "candidate-reason"));
        assertSingleFailure(TransportResult.Outcome.TIMED_OUT,
                message -> TransportResult.timedOut(message.messageId(), "response window elapsed"));
        assertSingleFailure(TransportResult.Outcome.CONNECTION_FAILED,
                message -> TransportResult.connectionFailed(message.messageId(), "ConnectFailed", "unavailable"));
        assertSingleFailure(TransportResult.Outcome.UNCLASSIFIED_RESPONSE,
                message -> TransportResult.unclassifiedResponse(message.messageId(), "Duplicate", "Persisted", ""));
    }

    @Test
    void rejectsMismatchedCorrelationInsteadOfCountingItAsAnAcknowledgement() {
        StubAdapter adapter = new StubAdapter(message -> TransportResult.acknowledged(
                "some-other-message", "Accepted", "Received", ""));
        BoundedAttemptRegistry registry = new BoundedAttemptRegistry(2);
        TransportEmissionHandler handler = new TransportEmissionHandler("run-1", adapter, registry);

        TransportFailureException failure = assertThrows(TransportFailureException.class,
                () -> handler.emit(emission("SM-1", SMART_METER, reading("SM-1", "TR-1"))));

        assertEquals(TransportResult.Outcome.PROTOCOL_ERROR, failure.result().outcome());
        assertEquals(TransportResult.Outcome.PROTOCOL_ERROR, registry.snapshot().getFirst().result().outcome());
        assertEquals(1, adapter.sendCount.get());
    }

    @Test
    void recordsAdapterExceptionsAndBoundsRetainedHistory() throws Exception {
        BoundedAttemptRegistry registry = new BoundedAttemptRegistry(2);
        AtomicInteger sends = new AtomicInteger();
        StubAdapter adapter = new StubAdapter(message -> {
            sends.incrementAndGet();
            if (sends.get() == 1) {
                throw new IllegalStateException("synthetic local failure");
            }
            return TransportResult.acknowledged(message.messageId(), "Accepted", "Received", "");
        });
        TransportEmissionHandler handler = new TransportEmissionHandler("run-1", adapter, registry);

        assertThrows(TransportFailureException.class,
                () -> handler.emit(emission("SM-1", SMART_METER, reading("SM-1", "TR-1"))));
        handler.emit(emission("SM-1", SMART_METER, reading("SM-1", "TR-1")));
        handler.emit(emission("SM-1", SMART_METER,
                new TelemetryReading(new EntityId("SM-1"), new EntityId("TR-1"),
                        "2026-01-01 00:00:30", bd("120"), bd("1"), bd("2"), "Normal")));

        assertEquals(2, registry.snapshot().size());
        assertEquals(1, registry.evictedRecords());
        assertEquals(TransportResult.Outcome.ACKNOWLEDGED, registry.snapshot().getLast().result().outcome());
    }

    @Test
    void preservesFieldReportAsSeparatePayloadAndRejectsInvalidConfiguration() {
        EntityId terminalId = new EntityId("FT-1");
        FieldReport report = FieldReport.fromTopology(topology(), terminalId,
                FieldReport.ReportKind.TRANSFORMER_OVERLOADED,
                new EntityId("TR-1"), Instant.parse("2026-01-01T00:00:00Z"));
        TransportEnvelope envelope = TransportEnvelope.fromEmission("run-1",
                emission(terminalId.value(), FIELD_TERMINAL, report));

        assertEquals(FIELD_TERMINAL, envelope.sourceKind());
        assertEquals(report, envelope.payload());
        assertEquals(1L, envelope.sequenceNumber());
        assertThrows(IllegalArgumentException.class,
                () -> new IceClientConfiguration("", "proxy", Duration.ofSeconds(1), ZoneId.of("UTC")));
        assertThrows(IllegalArgumentException.class,
                () -> new IceClientConfiguration("proxy", "proxy", Duration.ofNanos(1), ZoneId.of("UTC")));
    }

    private static void assertSingleFailure(
            TransportResult.Outcome expected, ResultFactory resultFactory) {
        StubAdapter adapter = new StubAdapter(resultFactory::create);
        BoundedAttemptRegistry registry = new BoundedAttemptRegistry(2);
        TransportEmissionHandler handler = new TransportEmissionHandler("run-1", adapter, registry);

        TransportFailureException failure = assertThrows(TransportFailureException.class,
                () -> handler.emit(emission("SM-1", SMART_METER, reading("SM-1", "TR-1"))));

        assertEquals(expected, failure.result().outcome());
        assertEquals(expected, registry.snapshot().getFirst().result().outcome());
        assertEquals(1, adapter.sendCount.get(), "T13 does not retry without an approved idempotency policy");
    }

    private static Emission emission(String id, edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind kind,
            Object payload) {
        return new Emission(new EntityId(id), kind, 0, payload);
    }

    private static TelemetryReading reading(String meter, String transformer) {
        return new TelemetryReading(new EntityId(meter), new EntityId(transformer),
                "2026-01-01 00:00:00", bd("120.125"), bd("1.250"), bd("8.375"), "Normal");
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

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @FunctionalInterface
    private interface ResultFactory {
        TransportResult create(TransportEnvelope message);
    }

    private static final class StubAdapter implements TransportAdapter {
        private final ResultFactory factory;
        private final AtomicInteger sendCount = new AtomicInteger();
        private final AtomicInteger closeCount = new AtomicInteger();

        private StubAdapter(ResultFactory factory) {
            this.factory = factory;
        }

        @Override
        public TransportResult send(TransportEnvelope message) {
            sendCount.incrementAndGet();
            return factory.create(message);
        }

        @Override
        public void close() {
            closeCount.incrementAndGet();
        }
    }
}
