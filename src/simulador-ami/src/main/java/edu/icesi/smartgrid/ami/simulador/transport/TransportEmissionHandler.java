package edu.icesi.smartgrid.ami.simulador.transport;

import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.Emission;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.EmissionHandler;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bridges T12 emissions to one transport attempt and a bounded local attempt registry. */
public final class TransportEmissionHandler implements EmissionHandler, AutoCloseable {
    private final String runId;
    private final TransportAdapter adapter;
    private final BoundedAttemptRegistry attempts;
    private final AtomicBoolean closed = new AtomicBoolean();

    public TransportEmissionHandler(
            String runId,
            TransportAdapter adapter,
            BoundedAttemptRegistry attempts) {
        this.runId = requireText(runId, "runId");
        this.adapter = Objects.requireNonNull(adapter, "adapter");
        this.attempts = Objects.requireNonNull(attempts, "attempts");
    }

    @Override
    public void emit(Emission emission) throws TransportFailureException {
        if (closed.get()) {
            throw new IllegalStateException("transport emission handler is closed");
        }
        TransportEnvelope message = TransportEnvelope.fromEmission(runId, emission);
        long startedAt = System.nanoTime();
        TransportResult result;
        attempts.attemptStarted();
        try {
            result = adapter.send(message);
        } catch (RuntimeException failure) {
            result = TransportResult.sendFailed(
                    message.messageId(), failure.getClass().getName(), safeMessage(failure));
        }
        long elapsedNanos = Math.max(0, System.nanoTime() - startedAt);
        if (result == null) {
            result = TransportResult.protocolError(message.messageId(), "adapter returned no outcome");
        } else if (!message.messageId().equals(result.messageId())) {
            result = TransportResult.protocolError(
                    message.messageId(), "response correlation ID does not match the sent message");
        }
        attempts.record(new AttemptRecord(message, 1, elapsedNanos, result));
        if (result.outcome() != TransportResult.Outcome.ACKNOWLEDGED) {
            throw new TransportFailureException(result);
        }
    }

    /** Closes the owned adapter once; callers should use try-with-resources around a run. */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            boolean interrupted = Thread.interrupted();
            try {
                adapter.close();
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private static String safeMessage(RuntimeException failure) {
        return failure.getMessage() == null ? "" : failure.getMessage();
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(name + " must be non-blank and contain no control characters");
        }
        return value;
    }
}
