package edu.icesi.smartgrid.ami.simulador.transport;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-process validation sink for local runs. Its acknowledgement means only that the envelope passed
 * local validation; it does not represent a network receiver, ingestion, or persistence result.
 */
public final class LocalValidationTransportAdapter implements TransportAdapter {
    private final AtomicBoolean closed = new AtomicBoolean();

    @Override
    public TransportResult send(TransportEnvelope message) {
        Objects.requireNonNull(message, "message");
        if (closed.get()) {
            return TransportResult.sendFailed(message.messageId(), "AdapterClosed", "adapter is closed");
        }
        return TransportResult.acknowledged(
                message.messageId(), "LOCAL_VALIDATION_ONLY", "LOCAL_VALIDATED", "no network receiver called");
    }

    @Override
    public void close() {
        closed.set(true);
    }
}
