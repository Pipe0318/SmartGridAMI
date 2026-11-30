package edu.icesi.smartgrid.ami.simulador.transport;

import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.FailureSelector;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Applies only explicitly selected, deterministic synthetic outcomes before delegating other messages. */
public final class FaultInjectingTransportAdapter implements TransportAdapter {
    private final TransportAdapter delegate;
    private final Map<FailureSelector, TransportResult.Outcome> failures;
    private final AtomicBoolean closed = new AtomicBoolean();

    public FaultInjectingTransportAdapter(
            TransportAdapter delegate, Map<FailureSelector, TransportResult.Outcome> failures) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.failures = Map.copyOf(Objects.requireNonNull(failures, "failures"));
        if (this.failures.isEmpty()) {
            throw new IllegalArgumentException("at least one explicit synthetic outcome is required");
        }
        for (TransportResult.Outcome outcome : this.failures.values()) {
            requireSyntheticOutcome(outcome);
        }
    }

    @Override
    public TransportResult send(TransportEnvelope message) {
        if (closed.get()) {
            throw new IllegalStateException("fault injecting adapter is closed");
        }
        Objects.requireNonNull(message, "message");
        TransportResult.Outcome outcome = failures.get(
                new FailureSelector(message.sourceKind(), message.deviceId(), message.sequenceNumber()));
        return outcome == null ? delegate.send(message) : synthetic(message.messageId(), outcome);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            delegate.close();
        }
    }

    private static TransportResult synthetic(String messageId, TransportResult.Outcome outcome) {
        return switch (outcome) {
            case REJECTED -> TransportResult.rejected(messageId, "SYNTHETIC_REJECTION", "configured fault profile");
            case UNCLASSIFIED_RESPONSE -> TransportResult.unclassifiedResponse(
                    messageId, "SYNTHETIC_UNCLASSIFIED", null, "configured fault profile");
            case TIMED_OUT -> TransportResult.timedOut(messageId, "synthetic timeout from configured profile");
            case CONNECTION_FAILED -> TransportResult.connectionFailed(
                    messageId, "SyntheticConnectionFailure", "synthetic connection failure from configured profile");
            case PROTOCOL_ERROR -> TransportResult.protocolError(messageId, "synthetic protocol error from configured profile");
            case SEND_FAILED -> TransportResult.sendFailed(messageId, "SyntheticSendFailure", "synthetic send failure from configured profile");
            case ACKNOWLEDGED -> throw new IllegalArgumentException("failure profile cannot synthesize ACK");
        };
    }

    private static void requireSyntheticOutcome(TransportResult.Outcome outcome) {
        Objects.requireNonNull(outcome, "synthetic outcome");
        if (outcome == TransportResult.Outcome.ACKNOWLEDGED) {
            throw new IllegalArgumentException("failure profile cannot synthesize ACK");
        }
    }
}
