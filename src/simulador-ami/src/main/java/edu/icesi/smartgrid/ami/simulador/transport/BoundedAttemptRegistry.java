package edu.icesi.smartgrid.ami.simulador.transport;

import java.util.ArrayDeque;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAttemptMetrics.DeviceKey;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;

/** Bounded process-local ring of recent attempts; it is not durable storage. */
public final class BoundedAttemptRegistry {
    private final int capacity;
    private final int deviceMetricCapacity;
    private final ArrayDeque<AttemptRecord> records;
    private final long[] outcomeCounts = new long[TransportResult.Outcome.values().length];
    private final Map<DeviceKey, MutableDeviceMetrics> byDevice = new HashMap<>();
    private long evictedRecords;
    private long totalElapsedNanos;
    private long untrackedDeviceAttempts;
    private final AtomicLong attemptsStarted = new AtomicLong();

    public BoundedAttemptRegistry(int capacity) {
        this(capacity, capacity);
    }

    /**
     * Creates a bounded recent-attempt ring and bounded per-device aggregates. Lifetime totals always include
     * every recorded attempt; by-device metrics are omitted only after the configured distinct-ID limit.
     */
    public BoundedAttemptRegistry(int capacity, int deviceMetricCapacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        if (deviceMetricCapacity < 1) {
            throw new IllegalArgumentException("deviceMetricCapacity must be positive");
        }
        this.capacity = capacity;
        this.deviceMetricCapacity = deviceMetricCapacity;
        this.records = new ArrayDeque<>(capacity);
    }

    public synchronized void record(AttemptRecord record) {
        Objects.requireNonNull(record, "record");
        if (records.size() == capacity) {
            records.removeFirst();
            evictedRecords++;
        }
        records.addLast(record);
        outcomeCounts[record.result().outcome().ordinal()] = Math.addExact(
                outcomeCounts[record.result().outcome().ordinal()], 1);
        totalElapsedNanos = Math.addExact(totalElapsedNanos, record.elapsedNanos());
        DeviceKey key = new DeviceKey(record.message().sourceKind(), record.message().deviceId());
        MutableDeviceMetrics deviceMetrics = byDevice.get(key);
        if (deviceMetrics == null && byDevice.size() < deviceMetricCapacity) {
            deviceMetrics = new MutableDeviceMetrics();
            byDevice.put(key, deviceMetrics);
        }
        if (deviceMetrics == null) {
            untrackedDeviceAttempts = Math.addExact(untrackedDeviceAttempts, 1);
        } else {
            deviceMetrics.record(record);
        }
    }

    /** Marks entry into a caller-owned adapter operation, including operations whose result is later unknown. */
    public void attemptStarted() {
        attemptsStarted.incrementAndGet();
    }

    public long attemptsStarted() {
        return attemptsStarted.get();
    }

    public synchronized List<AttemptRecord> snapshot() {
        return List.copyOf(records);
    }

    public synchronized long evictedRecords() {
        return evictedRecords;
    }

    /** Returns lifetime counters, including attempts no longer present in the bounded recent-record ring. */
    public synchronized TransportAttemptMetrics metrics() {
        Map<DeviceKey, DeviceAttemptMetrics> snapshot = new HashMap<>();
        byDevice.forEach((key, value) -> snapshot.put(key, value.snapshot()));
        return TransportAttemptMetrics.fromCounters(
                outcomeCounts.clone(), totalElapsedNanos, snapshot, untrackedDeviceAttempts);
    }

    public int capacity() {
        return capacity;
    }

    public int deviceMetricCapacity() {
        return deviceMetricCapacity;
    }

    private static final class MutableDeviceMetrics {
        private final long[] outcomes = new long[TransportResult.Outcome.values().length];
        private long elapsedNanos;

        private void record(AttemptRecord record) {
            int index = record.result().outcome().ordinal();
            outcomes[index] = Math.addExact(outcomes[index], 1);
            elapsedNanos = Math.addExact(elapsedNanos, record.elapsedNanos());
        }

        private DeviceAttemptMetrics snapshot() {
            long total = 0;
            for (long outcome : outcomes) {
                total = Math.addExact(total, outcome);
            }
            return new DeviceAttemptMetrics(total,
                    outcomes[TransportResult.Outcome.ACKNOWLEDGED.ordinal()],
                    outcomes[TransportResult.Outcome.REJECTED.ordinal()],
                    outcomes[TransportResult.Outcome.UNCLASSIFIED_RESPONSE.ordinal()],
                    outcomes[TransportResult.Outcome.TIMED_OUT.ordinal()],
                    outcomes[TransportResult.Outcome.CONNECTION_FAILED.ordinal()],
                    outcomes[TransportResult.Outcome.PROTOCOL_ERROR.ordinal()],
                    outcomes[TransportResult.Outcome.SEND_FAILED.ordinal()], elapsedNanos);
        }
    }
}
