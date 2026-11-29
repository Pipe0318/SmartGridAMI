package edu.icesi.smartgrid.ami.simulador.transport;

/** Lifetime outcome counters for attempts attributed to one source-kind/device identity. */
public record DeviceAttemptMetrics(
        long totalAttempts,
        long acknowledged,
        long rejected,
        long unclassifiedResponses,
        long timedOut,
        long connectionFailures,
        long protocolErrors,
        long sendFailures,
        long totalElapsedNanos) {
    public DeviceAttemptMetrics {
        if (totalAttempts < 0 || acknowledged < 0 || rejected < 0 || unclassifiedResponses < 0
                || timedOut < 0 || connectionFailures < 0 || protocolErrors < 0 || sendFailures < 0
                || totalElapsedNanos < 0) {
            throw new IllegalArgumentException("device attempt metrics must not be negative");
        }
        long outcomes = Math.addExact(Math.addExact(Math.addExact(acknowledged, rejected), unclassifiedResponses),
                Math.addExact(Math.addExact(timedOut, connectionFailures), Math.addExact(protocolErrors, sendFailures)));
        if (outcomes != totalAttempts) {
            throw new IllegalArgumentException("device outcome counters must sum to totalAttempts");
        }
    }
}
