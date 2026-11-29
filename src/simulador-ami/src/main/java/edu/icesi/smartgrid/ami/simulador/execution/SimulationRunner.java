package edu.icesi.smartgrid.ami.simulador.execution;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.generation.EmissionPlan;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAttemptMetrics;
import java.time.Duration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

/**
 * Executes already-created per-device iterators with bounded workers and bounded pending streams.
 * Duplicate identity detection retains one key per observed device for the duration of the run (O(D) memory).
 */
public final class SimulationRunner {
    private SimulationRunner() {}

    /**
     * Consumes the stream iterator lazily. It owns and always closes the worker pool it creates.
     * Interrupting the caller cancels active work and throws {@link InterruptedException}.
     */
    public static RunSummary run(
            Iterator<DeviceStream> deviceStreams,
            RunOptions options,
            EmissionHandler handler) throws InterruptedException {
        Objects.requireNonNull(deviceStreams, "deviceStreams");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(handler, "handler");
        if (!deviceStreams.hasNext()) {
            return RunSummary.empty();
        }

        int outstandingLimit = Math.addExact(options.maxConcurrentDevices(), options.maxPendingDeviceStreams());
        BlockingQueue<Runnable> taskQueue = options.maxPendingDeviceStreams() == 0
                ? new SynchronousQueue<>()
                : new ArrayBlockingQueue<>(options.maxPendingDeviceStreams());
        BlockingQueue<Future<DeviceOutcome>> completedQueue = new ArrayBlockingQueue<>(outstandingLimit);
        StreamMetrics metrics = new StreamMetrics();
        EmissionPacer pacer = new EmissionPacer(options.minimumWallInterval().toNanos());
        AtomicInteger threadIds = new AtomicInteger();
        ThreadFactory threadFactory = task -> {
            Thread thread = new Thread(task, "p2-simulator-worker-" + threadIds.incrementAndGet());
            thread.setDaemon(false);
            return thread;
        };
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                options.maxConcurrentDevices(),
                options.maxConcurrentDevices(),
                0L,
                TimeUnit.MILLISECONDS,
                taskQueue,
                threadFactory,
                new ThreadPoolExecutor.AbortPolicy());
        CompletionService<DeviceOutcome> completions =
                new ExecutorCompletionService<>(executor, completedQueue);
        Set<Future<DeviceOutcome>> outstanding = new HashSet<>();
        Set<StreamIdentity> identities = new HashSet<>(); // O(D), independent of emitted-message count
        long plannedSourceMessages = 0;
        long intentionallySuppressedMessages = 0;
        boolean allStreamPlansKnown = true;
        long dispatched = 0;
        long backpressureWaits = 0;
        int peakOutstanding = 0;
        int peakPending = 0;
        boolean sourceExhausted = false;

        try {
            while (!sourceExhausted || !outstanding.isEmpty()) {
                while (!sourceExhausted && outstanding.size() < outstandingLimit) {
                    if (!deviceStreams.hasNext()) {
                        sourceExhausted = true;
                        break;
                    }
                    DeviceStream stream = Objects.requireNonNull(deviceStreams.next(), "device stream");
                    if (!identities.add(new StreamIdentity(stream.sourceKind(), stream.deviceId()))) {
                        // Earlier callbacks may already have completed; detection cannot retract their effects.
                        throw new IllegalArgumentException("duplicate device stream identity in one simulation run: "
                                + stream.sourceKind() + ":" + stream.deviceId());
                    }
                    if (stream.payloads() instanceof EmissionPlan plan) {
                        long planned = plan.plannedSourceMessages();
                        long suppressed = plan.intentionallySuppressedMessages();
                        if (planned < 0 || suppressed < 0 || suppressed > planned) {
                            throw new IllegalArgumentException("stream emission plan has invalid cardinalities");
                        }
                        plannedSourceMessages = Math.addExact(plannedSourceMessages, planned);
                        intentionallySuppressedMessages = Math.addExact(
                                intentionallySuppressedMessages, suppressed);
                    } else {
                        allStreamPlansKnown = false;
                    }
                    Future<DeviceOutcome> future;
                    boolean waitedForWorkerSlot = false;
                    while (true) {
                        try {
                            future = completions.submit(() -> process(stream, handler, pacer, metrics));
                            break;
                        } catch (RejectedExecutionException transientCapacity) {
                            if (executor.isShutdown()) {
                                throw transientCapacity;
                            }
                            if (!waitedForWorkerSlot) {
                                backpressureWaits++;
                                waitedForWorkerSlot = true;
                            }
                            if (Thread.interrupted()) {
                                throw new InterruptedException("interrupted while waiting for a worker handoff");
                            }
                            // ExecutorCompletionService publishes completion just before its worker returns.
                            // With a SynchronousQueue, wait for that brief handoff instead of dropping the stream.
                            LockSupport.parkNanos(TimeUnit.MICROSECONDS.toNanos(100));
                        }
                    }
                    outstanding.add(future);
                    dispatched++;
                    peakOutstanding = Math.max(peakOutstanding, outstanding.size());
                    peakPending = Math.max(peakPending, executor.getQueue().size());
                }

                if (!outstanding.isEmpty()) {
                    if (!sourceExhausted && outstanding.size() >= outstandingLimit) {
                        if (deviceStreams.hasNext()) {
                            backpressureWaits++;
                        } else {
                            sourceExhausted = true;
                        }
                    }
                    Future<DeviceOutcome> completed = completions.take();
                    outstanding.remove(completed);
                    DeviceOutcome outcome = completed.get();
                    if (outcome.interrupted() != null) {
                        Thread.currentThread().interrupt();
                        throw outcome.interrupted();
                    }
                    if (outcome.failure() != null) {
                        metrics.failedDeviceStreams.incrementAndGet();
                        metrics.firstFailure.compareAndSet(null, outcome.failure());
                    } else {
                        metrics.completedDeviceStreams.incrementAndGet();
                    }
                }
            }

            executor.shutdown();
            awaitTermination(executor, options.terminationTimeout());
            return new RunSummary(
                    dispatched,
                    metrics.completedDeviceStreams.get(),
                    metrics.failedDeviceStreams.get(),
                    metrics.generatedMessages.get(),
                    metrics.attemptedEmissions.get(),
                    metrics.completedEmissions.get(),
                    metrics.failedEmissions.get(),
                    backpressureWaits,
                    metrics.peakConcurrentStreams.get(),
                    peakPending,
                    peakOutstanding,
                    Optional.ofNullable(metrics.firstFailure.get()));
        } catch (InterruptedException interrupted) {
            if (!stopNow(executor, outstanding, options.terminationTimeout())) {
                interrupted.addSuppressed(new IllegalStateException(
                        "a caller-owned emission handler did not stop after cancellation"));
            }
            Thread.currentThread().interrupt();
            throw cancellation(interrupted, sourceExhausted, allStreamPlansKnown,
                    plannedSourceMessages, intentionallySuppressedMessages, dispatched, backpressureWaits,
                    peakPending, peakOutstanding, metrics);
        } catch (ExecutionException executionFailure) {
            boolean terminated = stopNow(executor, outstanding, options.terminationTimeout());
            Throwable cause = executionFailure.getCause();
            if (!terminated) {
                cause.addSuppressed(new IllegalStateException(
                        "a caller-owned emission handler did not stop after runner shutdown"));
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Unexpected worker failure", cause);
        } catch (RuntimeException | Error failure) {
            if (!stopNow(executor, outstanding, options.terminationTimeout())) {
                failure.addSuppressed(new IllegalStateException(
                        "a caller-owned emission handler did not stop after runner shutdown"));
            }
            throw failure;
        }
    }

    private static DeviceOutcome process(
            DeviceStream stream, EmissionHandler handler, EmissionPacer pacer, StreamMetrics metrics) {
        int active = metrics.activeStreams.incrementAndGet();
        metrics.peakConcurrentStreams.accumulateAndGet(active, Math::max);
        long ordinal = 0;
        try {
            while (stream.payloads().hasNext()) {
                Object payload = stream.payloads().next();
                metrics.generatedMessages.incrementAndGet();
                Emission emission = new Emission(stream.deviceId(), stream.sourceKind(), ordinal, payload);
                try {
                    pacer.awaitNextOffer();
                    metrics.attemptedEmissions.incrementAndGet();
                    metrics.inFlightCallbacks.incrementAndGet();
                    try {
                        handler.emit(emission);
                        metrics.completedEmissions.incrementAndGet();
                    } finally {
                        metrics.inFlightCallbacks.decrementAndGet();
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return DeviceOutcome.interrupted(interrupted);
                } catch (Exception failure) {
                    metrics.failedEmissions.incrementAndGet();
                    return DeviceOutcome.failed(toFailure(stream, ordinal, FailureStage.HANDLER, failure));
                }
                if (Thread.currentThread().isInterrupted()) {
                    return DeviceOutcome.interrupted(new InterruptedException("simulation worker interrupted"));
                }
                ordinal++;
            }
            return DeviceOutcome.completed();
        } catch (Exception failure) {
            return DeviceOutcome.failed(toFailure(stream, ordinal, FailureStage.SOURCE, failure));
        } finally {
            metrics.activeStreams.decrementAndGet();
        }
    }

    private static Failure toFailure(
            DeviceStream stream, long ordinal, FailureStage stage, Exception failure) {
        String message = failure.getMessage();
        return new Failure(stream.deviceId(), stream.sourceKind(), ordinal, stage,
                failure.getClass().getName(), message == null ? "" : message);
    }

    private static SimulationCancellationException cancellation(
            InterruptedException cause,
            boolean sourceExhausted,
            boolean allStreamPlansKnown,
            long plannedSourceMessages,
            long intentionallySuppressedMessages,
            long dispatched,
            long backpressureWaits,
            int peakPending,
            int peakOutstanding,
            StreamMetrics metrics) {
        OptionalLong plannedSource = sourceExhausted && allStreamPlansKnown
                ? OptionalLong.of(plannedSourceMessages)
                : OptionalLong.empty();
        OptionalLong plannedMessages = plannedSource.isPresent()
                ? OptionalLong.of(plannedSource.getAsLong() - intentionallySuppressedMessages)
                : OptionalLong.empty();
        OptionalLong notGeneratedPlanned = plannedMessages.isPresent()
                        && plannedMessages.getAsLong() >= metrics.generatedMessages.get()
                ? OptionalLong.of(plannedMessages.getAsLong() - metrics.generatedMessages.get())
                : OptionalLong.empty();
        OptionalLong suppressed = plannedSource.isPresent()
                ? OptionalLong.of(intentionallySuppressedMessages)
                : OptionalLong.empty();
        RunSummary partial = new RunSummary(
                dispatched,
                metrics.completedDeviceStreams.get(),
                metrics.failedDeviceStreams.get(),
                metrics.generatedMessages.get(),
                metrics.attemptedEmissions.get(),
                metrics.completedEmissions.get(),
                metrics.failedEmissions.get(),
                backpressureWaits,
                metrics.peakConcurrentStreams.get(),
                peakPending,
                peakOutstanding,
                Optional.ofNullable(metrics.firstFailure.get()));
        CancellationSnapshot snapshot = new CancellationSnapshot(
                partial,
                plannedSource,
                plannedMessages,
                notGeneratedPlanned,
                suppressed,
                metrics.inFlightCallbacks.get(),
                Optional.empty());
        SimulationCancellationException enriched = new SimulationCancellationException(
                "simulation run was cancelled by interruption", snapshot, cause);
        for (Throwable suppressedCause : cause.getSuppressed()) {
            enriched.addSuppressed(suppressedCause);
        }
        return enriched;
    }

    private static void awaitTermination(ThreadPoolExecutor executor, Duration timeout)
            throws InterruptedException {
        if (!executor.awaitTermination(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
            executor.shutdownNow();
            if (!executor.awaitTermination(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
                throw new IllegalStateException("simulation worker pool did not terminate within the configured timeout");
            }
        }
    }

    private static boolean stopNow(
            ThreadPoolExecutor executor, Set<Future<DeviceOutcome>> outstanding, Duration timeout) {
        outstanding.forEach(future -> future.cancel(true));
        executor.shutdownNow();
        long timeoutNanos = timeout.toNanos();
        long deadline = System.nanoTime() + timeoutNanos;
        boolean interrupted = false;
        while (!executor.isTerminated()) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                break;
            }
            try {
                executor.awaitTermination(remaining, TimeUnit.NANOSECONDS);
            } catch (InterruptedException anotherInterrupt) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        return executor.isTerminated();
    }

    public record RunOptions(
            int maxConcurrentDevices,
            int maxPendingDeviceStreams,
            Duration minimumWallInterval,
            Duration terminationTimeout) {
        public RunOptions {
            Objects.requireNonNull(minimumWallInterval, "minimumWallInterval");
            Objects.requireNonNull(terminationTimeout, "terminationTimeout");
            if (maxConcurrentDevices < 1) {
                throw new IllegalArgumentException("maxConcurrentDevices must be positive");
            }
            if (maxPendingDeviceStreams < 0) {
                throw new IllegalArgumentException("maxPendingDeviceStreams must not be negative");
            }
            Math.addExact(maxConcurrentDevices, maxPendingDeviceStreams);
            if (minimumWallInterval.isNegative()) {
                throw new IllegalArgumentException("minimumWallInterval must not be negative");
            }
            if (terminationTimeout.isZero() || terminationTimeout.isNegative()) {
                throw new IllegalArgumentException("terminationTimeout must be positive");
            }
            try {
                long minimumNanos = minimumWallInterval.toNanos();
                if (minimumNanos > Long.MAX_VALUE / 4) {
                    throw new IllegalArgumentException("minimumWallInterval is too large");
                }
                if (terminationTimeout.toNanos() > Long.MAX_VALUE / 4) {
                    throw new IllegalArgumentException("terminationTimeout is too large");
                }
            } catch (ArithmeticException overflow) {
                throw new IllegalArgumentException("configured durations must fit nanosecond scheduling", overflow);
            }
        }
    }

    /** One lazily produced source; its iterator is consumed by a single worker in ordinal order. */
    public record DeviceStream(EntityId deviceId, SourceKind sourceKind, Iterator<?> payloads) {
        public DeviceStream {
            Objects.requireNonNull(deviceId, "deviceId");
            Objects.requireNonNull(sourceKind, "sourceKind");
            Objects.requireNonNull(payloads, "payloads");
        }
    }

    /** Local handoff to a caller-owned consumer; this is not an R12/R1 wire envelope or delivery receipt. */
    public record Emission(EntityId deviceId, SourceKind sourceKind, long ordinal, Object payload) {
        public Emission {
            Objects.requireNonNull(deviceId, "deviceId");
            Objects.requireNonNull(sourceKind, "sourceKind");
            Objects.requireNonNull(payload, "payload");
            if (ordinal < 0) {
                throw new IllegalArgumentException("ordinal must not be negative");
            }
            boolean validPayload = switch (sourceKind) {
                case SMART_METER, MACRO_METER -> payload instanceof TelemetryReading reading
                        && reading.meterId().equals(deviceId);
                case FIELD_TERMINAL -> payload instanceof FieldReport report
                        && report.terminalId().equals(deviceId);
            };
            if (!validPayload) {
                throw new IllegalArgumentException("payload type or device identity does not match sourceKind/deviceId");
            }
        }
    }

    @FunctionalInterface
    public interface EmissionHandler {
        /** Return only means the caller's local callback completed; it does not imply remote persistence. */
        void emit(Emission emission) throws Exception;
    }

    public enum SourceKind {
        SMART_METER,
        MACRO_METER,
        FIELD_TERMINAL
    }

    public enum FailureStage {
        SOURCE,
        HANDLER
    }

    public record Failure(
            EntityId deviceId,
            SourceKind sourceKind,
            long ordinal,
            FailureStage stage,
            String exceptionType,
            String message) {}

    public record RunSummary(
            long dispatchedDeviceStreams,
            long completedDeviceStreams,
            long failedDeviceStreams,
            long generatedMessages,
            long attemptedEmissions,
            long completedEmissions,
            long failedEmissions,
            long backpressureWaits,
            int peakConcurrentStreams,
            int peakPendingStreams,
            int peakOutstandingStreams,
            Optional<Failure> firstFailure) {
        public RunSummary {
            Objects.requireNonNull(firstFailure, "firstFailure");
        }

        /** Generated payloads that were not handed to the callback (for example, invalid payloads). */
        public long notOfferedMessages() {
            return generatedMessages - attemptedEmissions;
        }

        private static RunSummary empty() {
            return new RunSummary(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Optional.empty());
        }
    }

    /** Immutable accounting captured when the coordinator is interrupted. */
    public record CancellationSnapshot(
            RunSummary execution,
            OptionalLong plannedSourceMessages,
            OptionalLong plannedMessages,
            OptionalLong notGeneratedPlannedMessages,
            OptionalLong intentionallySuppressedMessages,
            long callbackOperationsInProgressOrUnknown,
            Optional<TransportProgress> transport) {
        public CancellationSnapshot {
            Objects.requireNonNull(execution, "execution");
            Objects.requireNonNull(plannedSourceMessages, "plannedSourceMessages");
            Objects.requireNonNull(plannedMessages, "plannedMessages");
            Objects.requireNonNull(notGeneratedPlannedMessages, "notGeneratedPlannedMessages");
            Objects.requireNonNull(intentionallySuppressedMessages, "intentionallySuppressedMessages");
            Objects.requireNonNull(transport, "transport");
            if (callbackOperationsInProgressOrUnknown < 0
                    || plannedSourceMessages.stream().anyMatch(value -> value < 0)
                    || plannedMessages.stream().anyMatch(value -> value < 0)
                    || notGeneratedPlannedMessages.stream().anyMatch(value -> value < 0)
                    || intentionallySuppressedMessages.stream().anyMatch(value -> value < 0)) {
                throw new IllegalArgumentException("cancellation snapshot counters must not be negative");
            }
        }

        /** Generated payloads that were not offered to the caller-owned callback. */
        public long generatedNotOfferedMessages() {
            return execution.notOfferedMessages();
        }

        public long generatedMessages() {
            return execution.generatedMessages();
        }

        public long offeredMessages() {
            return execution.attemptedEmissions();
        }

        /** Total known planned payloads left unoffered; empty when the lazy source cardinality is unknown. */
        public OptionalLong unofferedPlannedMessages() {
            if (plannedMessages.isEmpty() || plannedMessages.getAsLong() < execution.attemptedEmissions()) {
                return OptionalLong.empty();
            }
            return OptionalLong.of(plannedMessages.getAsLong() - execution.attemptedEmissions());
        }

        private CancellationSnapshot withTransport(TransportProgress progress) {
            return new CancellationSnapshot(execution, plannedSourceMessages, plannedMessages,
                    notGeneratedPlannedMessages, intentionallySuppressedMessages,
                    callbackOperationsInProgressOrUnknown, Optional.of(progress));
        }
    }

    /** Transport-side outcomes captured after the owned adapter has been closed. */
    public record TransportProgress(
            long attemptsStarted,
            long inFlightOrUnknownAttempts,
            TransportAttemptMetrics outcomes) {
        public TransportProgress {
            Objects.requireNonNull(outcomes, "outcomes");
            if (attemptsStarted < 0 || inFlightOrUnknownAttempts < 0
                    || attemptsStarted < outcomes.totalAttempts()
                    || inFlightOrUnknownAttempts != attemptsStarted - outcomes.totalAttempts()) {
                throw new IllegalArgumentException("transport progress does not reconcile started attempts and outcomes");
            }
        }
    }

    /** Interruption subtype preserves the existing InterruptedException API and carries immutable partial evidence. */
    public static final class SimulationCancellationException extends InterruptedException {
        private final CancellationSnapshot snapshot;

        private SimulationCancellationException(String message, CancellationSnapshot snapshot, Throwable cause) {
            super(message);
            this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
            if (cause != null) {
                initCause(cause);
            }
        }

        public CancellationSnapshot snapshot() {
            return snapshot;
        }

        public SimulationCancellationException withTransport(TransportProgress progress) {
            SimulationCancellationException enriched = new SimulationCancellationException(
                    getMessage(), snapshot.withTransport(progress), this);
            for (Throwable suppressedCause : getSuppressed()) {
                enriched.addSuppressed(suppressedCause);
            }
            return enriched;
        }
    }

    private static final class StreamMetrics {
        private final AtomicLong completedDeviceStreams = new AtomicLong();
        private final AtomicLong failedDeviceStreams = new AtomicLong();
        private final AtomicLong generatedMessages = new AtomicLong();
        private final AtomicLong attemptedEmissions = new AtomicLong();
        private final AtomicLong completedEmissions = new AtomicLong();
        private final AtomicLong failedEmissions = new AtomicLong();
        private final AtomicInteger inFlightCallbacks = new AtomicInteger();
        private final AtomicInteger activeStreams = new AtomicInteger();
        private final AtomicInteger peakConcurrentStreams = new AtomicInteger();
        private final AtomicReference<Failure> firstFailure = new AtomicReference<>();
    }

    private record DeviceOutcome(Failure failure, InterruptedException interrupted) {
        private static DeviceOutcome completed() {
            return new DeviceOutcome(null, null);
        }

        private static DeviceOutcome failed(Failure failure) {
            return new DeviceOutcome(failure, null);
        }

        private static DeviceOutcome interrupted(InterruptedException interrupted) {
            return new DeviceOutcome(null, interrupted);
        }
    }

    private record StreamIdentity(SourceKind sourceKind, EntityId deviceId) {}

    private static final class EmissionPacer {
        private final Object lock = new Object();
        private final long intervalNanos;
        private long nextOfferNanos;
        private boolean firstOffer = true;

        private EmissionPacer(long intervalNanos) {
            this.intervalNanos = intervalNanos;
        }

        private void awaitNextOffer() throws InterruptedException {
            if (intervalNanos == 0) {
                if (Thread.interrupted()) {
                    throw new InterruptedException("simulation worker interrupted while pacing");
                }
                return;
            }
            long reservedTime;
            synchronized (lock) {
                long now = System.nanoTime();
                if (firstOffer) {
                    reservedTime = now;
                    firstOffer = false;
                } else {
                    reservedTime = nextOfferNanos - now <= 0 ? now : nextOfferNanos;
                }
                nextOfferNanos = reservedTime + intervalNanos;
            }
            while (true) {
                if (Thread.interrupted()) {
                    throw new InterruptedException("simulation worker interrupted while pacing");
                }
                long remaining = reservedTime - System.nanoTime();
                if (remaining <= 0) {
                    return;
                }
                LockSupport.parkNanos(remaining);
            }
        }
    }
}
