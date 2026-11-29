package edu.icesi.smartgrid.ami.simulador.transport;

import java.util.Objects;

/** Fails the current device stream without retrying or converting uncertainty into rejection. */
public final class TransportFailureException extends Exception {
    private final TransportResult result;

    public TransportFailureException(TransportResult result) {
        super(message(Objects.requireNonNull(result, "result")));
        if (result.outcome() == TransportResult.Outcome.ACKNOWLEDGED) {
            throw new IllegalArgumentException("an acknowledged result is not a transport failure");
        }
        this.result = result;
    }

    public TransportResult result() {
        return result;
    }

    private static String message(TransportResult result) {
        return "Transport attempt " + result.outcome() + " for message " + result.messageId()
                + result.reasonCode().map(reason -> ": " + reason).orElse("")
                + result.failureMessage().map(detail -> ": " + detail).orElse("");
    }
}
