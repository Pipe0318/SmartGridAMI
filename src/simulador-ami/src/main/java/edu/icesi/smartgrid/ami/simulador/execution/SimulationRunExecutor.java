package edu.icesi.smartgrid.ami.simulador.execution;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.DeviceStream;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.RunSummary;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.DeviceCounts;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.FailureSelector;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.Profile;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import edu.icesi.smartgrid.ami.simulador.transport.BoundedAttemptRegistry;
import edu.icesi.smartgrid.ami.simulador.transport.FaultInjectingTransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAdapter;
import edu.icesi.smartgrid.ami.simulador.transport.TransportAttemptMetrics;
import edu.icesi.smartgrid.ami.simulador.transport.TransportEmissionHandler;
import edu.icesi.smartgrid.ami.simulador.transport.TransportResult;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

/** Integrates the configured profile, topology, lazy source factory, bounded runner, and selected adapter. */
public final class SimulationRunExecutor {
    private SimulationRunExecutor() {}

    public static RunManifest run(
            SimulationRunConfiguration configuration,
            TopologySnapshot topology,
            DeviceStreamFactory streamFactory,
            TransportAdapterFactory adapterFactory) throws InterruptedException {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(topology, "topology");
        Objects.requireNonNull(streamFactory, "streamFactory");
        Objects.requireNonNull(adapterFactory, "adapterFactory");
        validateCounts(configuration.deviceCounts(), topology);
        validateFailureSelectors(configuration, topology);

        Instant startedAt = Instant.now();
        long startedNanos = System.nanoTime();
        TransportAdapter adapter = Objects.requireNonNull(
                adapterFactory.create(configuration.transportAdapterId()), "transport adapter");
        if (configuration.profile() == Profile.FAILURE_INJECTION) {
            adapter = new FaultInjectingTransportAdapter(adapter, configuration.injectedFailures());
        }

        int deviceMetricCapacity = (int) Math.max(1L,
                Math.min(Integer.MAX_VALUE, configuration.expectedDeviceStreams()));
        BoundedAttemptRegistry attempts = new BoundedAttemptRegistry(
                configuration.attemptBufferCapacity(), deviceMetricCapacity);
        RunSummary summary;
        TransportEmissionHandler handler = new TransportEmissionHandler(configuration.runId(), adapter, attempts);
        try (handler) {
            summary = SimulationRunner.run(
                    new TopologyStreamIterator(configuration, topology, streamFactory),
                    configuration.executionOptions(), handler);
        } catch (SimulationRunner.SimulationCancellationException cancelled) {
            TransportAttemptMetrics partialMetrics = attempts.metrics();
            long attemptsStarted = attempts.attemptsStarted();
            SimulationRunner.TransportProgress transportProgress = new SimulationRunner.TransportProgress(
                    attemptsStarted, attemptsStarted - partialMetrics.totalAttempts(), partialMetrics);
            Thread.currentThread().interrupt();
            throw cancelled.withTransport(transportProgress);
        }

        Instant finishedAt = Instant.now();
        long wallNanos = Math.max(0, System.nanoTime() - startedNanos);
        TransportAttemptMetrics metrics = attempts.metrics();
        RunManifest.Status status = summary.failedDeviceStreams() == 0 && summary.failedEmissions() == 0
                ? RunManifest.Status.COMPLETED
                : RunManifest.Status.COMPLETED_WITH_FAILURES;
        return new RunManifest(configuration, startedAt, finishedAt,
                java.time.Duration.ofNanos(wallNanos), summary, metrics,
                attempts.evictedRecords(), attempts.snapshot().size(), status);
    }

    private static void validateCounts(DeviceCounts expected, TopologySnapshot topology) {
        if (expected.smartMeters() != topology.smartMetersById().size()
                || expected.macroMeters() != topology.macroMetersById().size()
                || expected.fieldTerminals() != topology.fieldTerminalsById().size()) {
            throw new IllegalArgumentException("configured device counts do not match the validated topology snapshot");
        }
    }

    private static void validateFailureSelectors(
            SimulationRunConfiguration configuration, TopologySnapshot topology) {
        for (FailureSelector selector : configuration.injectedFailures().keySet()) {
            boolean knownDevice = switch (selector.sourceKind()) {
                case SMART_METER -> topology.smartMetersById().containsKey(selector.deviceId());
                case MACRO_METER -> topology.macroMetersById().containsKey(selector.deviceId());
                case FIELD_TERMINAL -> topology.fieldTerminalsById().containsKey(selector.deviceId());
            };
            if (!knownDevice) {
                throw new IllegalArgumentException("failure selector references a device outside the topology");
            }
            if (selector.sourceKind() != SourceKind.FIELD_TERMINAL
                    && selector.sequenceNumber() > configuration.sampleCount()) {
                throw new IllegalArgumentException("failure selector sequence exceeds configured telemetry samples");
            }
        }
    }

    @FunctionalInterface
    public interface DeviceStreamFactory {
        DeviceStream create(
                SimulationRunConfiguration configuration,
                TopologySnapshot topology,
                DeviceReference device);
    }

    @FunctionalInterface
    public interface TransportAdapterFactory {
        /** Resolves the externally selected adapter identifier; this executor never invents endpoints. */
        TransportAdapter create(String adapterId);
    }

    public record DeviceReference(EntityId deviceId, SourceKind sourceKind) {
        public DeviceReference {
            Objects.requireNonNull(deviceId, "deviceId");
            Objects.requireNonNull(sourceKind, "sourceKind");
        }
    }

    private static final class TopologyStreamIterator implements Iterator<DeviceStream> {
        private final SimulationRunConfiguration configuration;
        private final TopologySnapshot topology;
        private final DeviceStreamFactory factory;
        private final Iterator<SmartMeter> smartMeters;
        private final Iterator<MacroMeter> macroMeters;
        private final Iterator<FieldTerminal> terminals;
        private int sourceIndex;

        private TopologyStreamIterator(
                SimulationRunConfiguration configuration,
                TopologySnapshot topology,
                DeviceStreamFactory factory) {
            this.configuration = configuration;
            this.topology = topology;
            this.factory = factory;
            smartMeters = topology.smartMetersById().values().iterator();
            macroMeters = topology.macroMetersById().values().iterator();
            terminals = topology.fieldTerminalsById().values().iterator();
        }

        @Override
        public boolean hasNext() {
            advanceSource();
            return switch (sourceIndex) {
                case 0 -> smartMeters.hasNext();
                case 1 -> macroMeters.hasNext();
                case 2 -> terminals.hasNext();
                default -> false;
            };
        }

        @Override
        public DeviceStream next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            DeviceReference reference = switch (sourceIndex) {
                case 0 -> new DeviceReference(smartMeters.next().id(), SourceKind.SMART_METER);
                case 1 -> new DeviceReference(macroMeters.next().id(), SourceKind.MACRO_METER);
                case 2 -> new DeviceReference(terminals.next().id(), SourceKind.FIELD_TERMINAL);
                default -> throw new NoSuchElementException();
            };
            DeviceStream stream = Objects.requireNonNull(
                    factory.create(configuration, topology, reference), "created device stream");
            if (!stream.deviceId().equals(reference.deviceId()) || stream.sourceKind() != reference.sourceKind()) {
                throw new IllegalArgumentException("stream factory returned a stream for a different topology device");
            }
            return stream;
        }

        private void advanceSource() {
            while (sourceIndex < 3) {
                boolean available = switch (sourceIndex) {
                    case 0 -> smartMeters.hasNext();
                    case 1 -> macroMeters.hasNext();
                    default -> terminals.hasNext();
                };
                if (available) {
                    return;
                }
                sourceIndex++;
            }
        }
    }
}
