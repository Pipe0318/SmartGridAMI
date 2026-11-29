package edu.icesi.smartgrid.ami.simulador.execution;

import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.RunSummary;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAttemptMetrics;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.OptionalDouble;

/** Immutable in-memory evidence for a normally finished local run; it is not durable storage. */
public record RunManifest(
        SimulationRunConfiguration configuration,
        Instant startedAt,
        Instant finishedAt,
        Duration wallDuration,
        RunSummary execution,
        TransportAttemptMetrics transport,
        long evictedAttemptRecords,
        int retainedAttemptRecords,
        Status status) {
    public RunManifest {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(finishedAt, "finishedAt");
        Objects.requireNonNull(wallDuration, "wallDuration");
        Objects.requireNonNull(execution, "execution");
        Objects.requireNonNull(transport, "transport");
        Objects.requireNonNull(status, "status");
        if (wallDuration.isNegative()) {
            throw new IllegalArgumentException("wallDuration must not be negative");
        }
        if (evictedAttemptRecords < 0 || retainedAttemptRecords < 0) {
            throw new IllegalArgumentException("attempt record counts must not be negative");
        }
        if (execution.dispatchedDeviceStreams() != configuration.expectedDeviceStreams()) {
            throw new IllegalArgumentException("manifest stream count does not match configured topology counts");
        }
        if (transport.totalAttempts() != execution.attemptedEmissions()) {
            throw new IllegalArgumentException("transport attempt metrics do not reconcile with runner emissions");
        }
        if (transport.untrackedDeviceAttempts() != 0
                || transport.byDevice().size() > configuration.expectedDeviceStreams()) {
            throw new IllegalArgumentException("T14 per-device metrics must cover the validated topology inventory");
        }
        Status expectedStatus = execution.failedDeviceStreams() == 0 && execution.failedEmissions() == 0
                ? Status.COMPLETED
                : Status.COMPLETED_WITH_FAILURES;
        if (status != expectedStatus) {
            throw new IllegalArgumentException("manifest status does not match execution outcomes");
        }
        if (retainedAttemptRecords + evictedAttemptRecords != transport.totalAttempts()) {
            throw new IllegalArgumentException("retained and evicted records must reconcile with total attempts");
        }
    }

    public Duration simulatedDuration() {
        return configuration.simulatedDuration();
    }

    public long generatedMessages() {
        return execution.generatedMessages();
    }

    public long notOfferedMessages() {
        return execution.notOfferedMessages();
    }

    /** Attempt throughput over the local run wall duration; empty for a zero-duration observation window. */
    public OptionalDouble attemptsPerSecond() {
        double seconds = wallDuration.getSeconds() + wallDuration.getNano() / 1_000_000_000.0;
        return seconds == 0.0
                ? OptionalDouble.empty()
                : OptionalDouble.of(transport.totalAttempts() / seconds);
    }

    /** Mean adapter-call latency in nanoseconds; this is not end-to-end processing latency. */
    public OptionalDouble meanAttemptLatencyNanos() {
        return transport.totalAttempts() == 0
                ? OptionalDouble.empty()
                : OptionalDouble.of((double) transport.totalElapsedNanos() / transport.totalAttempts());
    }

    /** Fraction of outcomes classified as adapter ACK; not an ingestion or persistence success rate. */
    public OptionalDouble acknowledgementRatePercent() {
        return transport.totalAttempts() == 0
                ? OptionalDouble.empty()
                : OptionalDouble.of(100.0 * transport.acknowledged() / transport.totalAttempts());
    }

    public enum Status {
        COMPLETED,
        COMPLETED_WITH_FAILURES
    }
}
