package edu.icesi.smartgrid.ami.simulador.transport;

import java.util.Objects;
import java.util.Map;
import java.util.Collections;
import java.util.Comparator;
import java.util.TreeMap;

/** Lifetime counters for attempts observed by one in-memory registry, independent of ring eviction. */
public record TransportAttemptMetrics(
        long totalAttempts,
        long acknowledged,
        long rejected,
        long unclassifiedResponses,
        long timedOut,
        long connectionFailures,
        long protocolErrors,
        long sendFailures,
        long totalElapsedNanos,
        Map<DeviceKey, DeviceAttemptMetrics> byDevice,
        long untrackedDeviceAttempts) {
    public TransportAttemptMetrics {
        Objects.requireNonNull(byDevice, "byDevice");
        Map<DeviceKey, DeviceAttemptMetrics> ordered = new TreeMap<>(Comparator
                .comparing((DeviceKey key) -> key.sourceKind().ordinal())
                .thenComparing(key -> key.deviceId().value()));
        ordered.putAll(byDevice);
        byDevice = Collections.unmodifiableMap(ordered);
        if (totalAttempts < 0 || acknowledged < 0 || rejected < 0 || unclassifiedResponses < 0
                || timedOut < 0 || connectionFailures < 0 || protocolErrors < 0 || sendFailures < 0
                || totalElapsedNanos < 0 || untrackedDeviceAttempts < 0) {
            throw new IllegalArgumentException("transport metrics must not be negative");
        }
        long classified = Math.addExact(Math.addExact(Math.addExact(acknowledged, rejected), unclassifiedResponses),
                Math.addExact(Math.addExact(timedOut, connectionFailures), Math.addExact(protocolErrors, sendFailures)));
        if (classified != totalAttempts) {
            throw new IllegalArgumentException("outcome counters must sum to totalAttempts");
        }
        long tracked = 0;
        for (DeviceAttemptMetrics metrics : byDevice.values()) {
            tracked = Math.addExact(tracked, metrics.totalAttempts());
        }
        if (Math.addExact(tracked, untrackedDeviceAttempts) != totalAttempts) {
            throw new IllegalArgumentException("per-device and untracked counters must reconcile with totalAttempts");
        }
    }

    public static TransportAttemptMetrics empty() {
        return new TransportAttemptMetrics(0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), 0);
    }

    static TransportAttemptMetrics fromCounters(
            long[] counters,
            long totalElapsedNanos,
            Map<DeviceKey, DeviceAttemptMetrics> byDevice,
            long untrackedDeviceAttempts) {
        Objects.requireNonNull(counters, "counters");
        if (counters.length != TransportResult.Outcome.values().length) {
            throw new IllegalArgumentException("counter array does not match transport outcome count");
        }
        long total = 0;
        for (long count : counters) {
            total = Math.addExact(total, count);
        }
        return new TransportAttemptMetrics(total,
                counters[TransportResult.Outcome.ACKNOWLEDGED.ordinal()],
                counters[TransportResult.Outcome.REJECTED.ordinal()],
                counters[TransportResult.Outcome.UNCLASSIFIED_RESPONSE.ordinal()],
                counters[TransportResult.Outcome.TIMED_OUT.ordinal()],
                counters[TransportResult.Outcome.CONNECTION_FAILED.ordinal()],
                counters[TransportResult.Outcome.PROTOCOL_ERROR.ordinal()],
                counters[TransportResult.Outcome.SEND_FAILED.ordinal()], totalElapsedNanos,
                byDevice, untrackedDeviceAttempts);
    }

    public record DeviceKey(
            edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind sourceKind,
            edu.icesi.smartgrid.ami.simulador.domain.EntityId deviceId) {
        public DeviceKey {
            Objects.requireNonNull(sourceKind, "sourceKind");
            Objects.requireNonNull(deviceId, "deviceId");
        }
    }
}
