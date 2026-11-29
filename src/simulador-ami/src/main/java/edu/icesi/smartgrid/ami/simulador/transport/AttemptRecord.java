package edu.icesi.smartgrid.ami.simulador.transport;

import java.util.Objects;

/** One locally observed send attempt; elapsed time uses a monotonic clock. */
public record AttemptRecord(
        TransportEnvelope message,
        int attemptNumber,
        long elapsedNanos,
        TransportResult result) {
    public AttemptRecord {
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(result, "result");
        if (attemptNumber < 1) {
            throw new IllegalArgumentException("attemptNumber must be positive");
        }
        if (elapsedNanos < 0) {
            throw new IllegalArgumentException("elapsedNanos must not be negative");
        }
        if (!message.messageId().equals(result.messageId())) {
            throw new IllegalArgumentException("attempt result must match the message correlation ID");
        }
    }
}
