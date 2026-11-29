package edu.icesi.smartgrid.ami.simulador.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.Emission;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import java.math.BigDecimal;
import java.util.List;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAttemptMetrics.DeviceKey;
import org.junit.jupiter.api.Test;

class T14AttemptMetricsTest {
    @Test
    void lifetimeOutcomeMetricsRemainCompleteWhenTheRecentAttemptRingEvictsRecords() {
        BoundedAttemptRegistry registry = new BoundedAttemptRegistry(2, 1);
        List<TransportResult> outcomes = List.of(
                TransportResult.acknowledged("x", "Accepted", "Received", ""),
                TransportResult.rejected("x", "Rejected", "synthetic"),
                TransportResult.unclassifiedResponse("x", "Unknown", null, "synthetic"),
                TransportResult.timedOut("x", "ambiguous"),
                TransportResult.connectionFailed("x", "Connect", "offline"),
                TransportResult.protocolError("x", "bad correlation"),
                TransportResult.sendFailed("x", "Local", "adapter failure"));

        for (int ordinal = 0; ordinal < outcomes.size(); ordinal++) {
            TelemetryReading reading = new TelemetryReading(new EntityId("SM-1"), new EntityId("TR-1"),
                    "2026-01-01 00:00:00", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, "SYNTHETIC");
            TransportEnvelope envelope = TransportEnvelope.fromEmission("metrics-run",
                    new Emission(new EntityId("SM-1"), SourceKind.SMART_METER, ordinal, reading));
            TransportResult source = outcomes.get(ordinal);
            TransportResult correlated = recorrelation(source, envelope.messageId());
            registry.record(new AttemptRecord(envelope, 1, ordinal + 1L, correlated));
        }

        TransportAttemptMetrics metrics = registry.metrics();
        assertEquals(7, metrics.totalAttempts());
        assertEquals(1, metrics.acknowledged());
        assertEquals(1, metrics.rejected());
        assertEquals(1, metrics.unclassifiedResponses());
        assertEquals(1, metrics.timedOut());
        assertEquals(1, metrics.connectionFailures());
        assertEquals(1, metrics.protocolErrors());
        assertEquals(1, metrics.sendFailures());
        assertEquals(28, metrics.totalElapsedNanos());
        assertEquals(0, metrics.untrackedDeviceAttempts());
        assertEquals(7, metrics.byDevice().get(new DeviceKey(SourceKind.SMART_METER, new EntityId("SM-1")))
                .totalAttempts());
        assertEquals(2, registry.snapshot().size());
        assertEquals(5, registry.evictedRecords());
    }

    private static TransportResult recorrelation(TransportResult result, String id) {
        return switch (result.outcome()) {
            case ACKNOWLEDGED -> TransportResult.acknowledged(id,
                    result.remoteStatus().orElseThrow(), result.acknowledgementStage().orElse(null),
                    result.reasonCode().orElse(null));
            case REJECTED -> TransportResult.rejected(id, result.remoteStatus().orElseThrow(),
                    result.reasonCode().orElse(null));
            case UNCLASSIFIED_RESPONSE -> TransportResult.unclassifiedResponse(id,
                    result.remoteStatus().orElseThrow(), result.acknowledgementStage().orElse(null),
                    result.reasonCode().orElse(null));
            case TIMED_OUT -> TransportResult.timedOut(id, result.failureMessage().orElse(null));
            case CONNECTION_FAILED -> TransportResult.connectionFailed(id,
                    result.failureType().orElseThrow(), result.failureMessage().orElse(null));
            case PROTOCOL_ERROR -> TransportResult.protocolError(id, result.failureMessage().orElse(null));
            case SEND_FAILED -> TransportResult.sendFailed(id,
                    result.failureType().orElseThrow(), result.failureMessage().orElse(null));
        };
    }
}
