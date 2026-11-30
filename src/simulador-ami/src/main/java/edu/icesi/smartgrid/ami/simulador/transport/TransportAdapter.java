package edu.icesi.smartgrid.ami.simulador.transport;

/** Contract-neutral outbound transport port. Implementations must be safe for concurrent sends. */
public interface TransportAdapter extends AutoCloseable {
    /** Performs one configured send attempt; this method must not retry implicitly. */
    TransportResult send(TransportEnvelope message);

    /** Releases resources owned by this adapter. */
    @Override
    void close();
}
