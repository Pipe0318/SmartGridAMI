package edu.icesi.smartgrid.ami.simulador.generation;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneRules;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

/**
 * Creates lazy per-meter telemetry sequences using a caller-supplied synthetic profile.
 * Each iterator owns its state and derives per-sample seeds from the run seed and device ID.
 */
public final class TelemetryGenerator {
    private static final long FNV64_OFFSET_BASIS = 0xcbf29ce484222325L;
    private static final long FNV64_PRIME = 0x100000001b3L;
    private static final long GOLDEN_GAMMA = 0x9e3779b97f4a7c15L;
    private static final MathContext ENERGY_CONTEXT = MathContext.DECIMAL128;
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);
    private static final DateTimeFormatter R12_TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT);

    private TelemetryGenerator() {}

    /** Resolve the meter from the validated T09 snapshot before generating any samples. */
    public static Iterator<TelemetryReading> generateSmartMeter(
            TopologySnapshot topology,
            EntityId meterId,
            ConsumerProfile consumerProfile,
            GenerationRequest request,
            MeasurementProfile profile) {
        Objects.requireNonNull(topology, "topology");
        Objects.requireNonNull(consumerProfile, "consumerProfile");
        SmartMeter meter = topology.requireSmartMeter(meterId);
        return sequence(meter.id(), meter.transformerId(), "SMART_METER", Optional.of(consumerProfile),
                request, profile);
    }

    /** Resolve the macro meter from the validated T09 snapshot before generating any samples. */
    public static Iterator<TelemetryReading> generateMacroMeter(
            TopologySnapshot topology,
            EntityId meterId,
            GenerationRequest request,
            MeasurementProfile profile) {
        Objects.requireNonNull(topology, "topology");
        MacroMeter meter = topology.requireMacroMeter(meterId);
        return sequence(meter.id(), meter.transformerId(), "MACRO_METER", Optional.empty(), request, profile);
    }

    private static Iterator<TelemetryReading> sequence(
            EntityId meterId,
            EntityId transformerId,
            String meterKind,
            Optional<ConsumerProfile> consumerProfile,
            GenerationRequest request,
            MeasurementProfile profile) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(profile, "profile");
        BigDecimal intervalHours = durationHours(request.cadence());
        long deviceSeed = mix64(request.seed() ^ stableHash(meterKind + ":" + meterId.value()));

        Iterator<TelemetryReading> source = new Iterator<>() {
            private int generated;
            private BigDecimal cumulativeKwh = request.initialCumulativeKwh();
            private BigDecimal previousPowerKw;

            @Override
            public boolean hasNext() {
                return generated < request.sampleCount();
            }

            @Override
            public TelemetryReading next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }

                Instant sampleInstant = request.start().plus(request.cadence().multipliedBy(generated));
                BigDecimal nextCumulative = cumulativeKwh;
                if (previousPowerKw != null) {
                    BigDecimal intervalEnergy = previousPowerKw.multiply(intervalHours, ENERGY_CONTEXT);
                    nextCumulative = cumulativeKwh.add(intervalEnergy);
                }

                long sampleSeed = mix64(deviceSeed + GOLDEN_GAMMA * generated);
                SampleContext context = new SampleContext(sampleSeed, generated, sampleInstant, consumerProfile);
                Measurements measurements = Objects.requireNonNull(profile.sample(context), "profile result");
                String timestamp = sampleInstant.atZone(request.zoneId()).toLocalDateTime().format(R12_TIMESTAMP);
                TelemetryReading reading = new TelemetryReading(
                        meterId,
                        transformerId,
                        timestamp,
                        measurements.voltageRms(),
                        measurements.activePowerKw(),
                        nextCumulative,
                        request.eventCode());

                cumulativeKwh = nextCumulative;
                previousPowerKw = measurements.activePowerKw();
                generated++;
                return reading;
            }
        };
        return new PlannedIterator<>(source, request.sampleCount(), 0);
    }

    private static final class PlannedIterator<T> implements Iterator<T>, EmissionPlan {
        private final Iterator<T> delegate;
        private final long plannedSourceMessages;
        private final long intentionallySuppressedMessages;

        private PlannedIterator(Iterator<T> delegate, long plannedSourceMessages, long intentionallySuppressedMessages) {
            this.delegate = delegate;
            this.plannedSourceMessages = plannedSourceMessages;
            this.intentionallySuppressedMessages = intentionallySuppressedMessages;
        }

        @Override
        public boolean hasNext() {
            return delegate.hasNext();
        }

        @Override
        public T next() {
            return delegate.next();
        }

        @Override
        public long plannedSourceMessages() {
            return plannedSourceMessages;
        }

        @Override
        public long intentionallySuppressedMessages() {
            return intentionallySuppressedMessages;
        }
    }

    private static BigDecimal durationHours(Duration duration) {
        BigDecimal seconds = BigDecimal.valueOf(duration.getSeconds())
                .add(BigDecimal.valueOf(duration.getNano(), 9));
        return seconds.divide(SECONDS_PER_HOUR, ENERGY_CONTEXT);
    }

    private static long stableHash(String value) {
        long hash = FNV64_OFFSET_BASIS;
        for (byte valueByte : value.getBytes(StandardCharsets.UTF_8)) {
            hash ^= valueByte & 0xffL;
            hash *= FNV64_PRIME;
        }
        return hash;
    }

    /** Validates that the candidate local R12 timestamps stay representable and unambiguous. */
    public static void validateTemporalProjection(Instant start, ZoneId zoneId, Duration cadence, int sampleCount) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(cadence, "cadence");
        if (sampleCount < 0 || cadence.isZero() || cadence.isNegative() || cadence.getNano() != 0
                || start.getNano() != 0) {
            throw new IllegalArgumentException("temporal validation requires whole-second start/cadence and non-negative count");
        }
        if (sampleCount == 0) {
            return;
        }
        Instant last;
        try {
            last = start.plus(cadence.multipliedBy(sampleCount - 1L));
        } catch (ArithmeticException | java.time.DateTimeException overflow) {
            throw new IllegalArgumentException("sample timeline exceeds the supported instant range", overflow);
        }

        LocalDateTime firstLocal;
        LocalDateTime lastLocal;
        try {
            firstLocal = start.atZone(zoneId).toLocalDateTime();
            lastLocal = last.atZone(zoneId).toLocalDateTime();
        } catch (java.time.DateTimeException overflow) {
            throw new IllegalArgumentException("sample timeline cannot be projected into the candidate timestamp format",
                    overflow);
        }
        requireCandidateTimestamp(firstLocal);
        requireCandidateTimestamp(lastLocal);

        ZoneRules rules = zoneId.getRules();
        if (rules.getValidOffsets(firstLocal).size() != 1
                || containsSampleDuringOverlap(start, cadence, sampleCount, last, rules)) {
            throw new IllegalArgumentException(
                    "sample timeline intersects an ambiguous DST overlap that R12 local timestamps cannot disambiguate");
        }
    }

    private static void requireCandidateTimestamp(LocalDateTime local) {
        String rendered = local.format(R12_TIMESTAMP);
        if (rendered.length() != 19) {
            throw new IllegalArgumentException("sample timeline cannot be represented by the candidate R12 timestamp format");
        }
    }

    private static boolean containsSampleDuringOverlap(
            Instant start, Duration cadence, int sampleCount, Instant last, ZoneRules rules) {
        long cadenceSeconds = cadence.getSeconds();
        ZoneOffsetTransition transition = rules.nextTransition(start);
        while (transition != null) {
            Duration overlap = transition.getDuration().abs();
            Instant transitionInstant = transition.getInstant();
            Instant overlapStart = transitionInstant.minus(overlap);
            if (overlapStart.isAfter(last)) {
                return false;
            }
            if (transition.isOverlap()) {
                Instant repeatedLocalTimeEnds = transitionInstant.plus(overlap);
                if (hasSampleInHalfOpenRange(start, cadenceSeconds, sampleCount,
                        overlapStart, transitionInstant)
                        || hasSampleInHalfOpenRange(start, cadenceSeconds, sampleCount,
                                transitionInstant, repeatedLocalTimeEnds)) {
                    return true;
                }
            }
            transition = rules.nextTransition(transitionInstant);
        }
        return false;
    }

    private static boolean hasSampleInHalfOpenRange(
            Instant start, long cadenceSeconds, int sampleCount, Instant rangeStart, Instant rangeEnd) {
        long deltaSeconds = rangeStart.getEpochSecond() - start.getEpochSecond();
        long firstIndex = deltaSeconds <= 0 ? 0 : deltaSeconds / cadenceSeconds
                + (deltaSeconds % cadenceSeconds == 0 ? 0 : 1);
        if (firstIndex >= sampleCount) {
            return false;
        }
        Instant candidate = start.plusSeconds(Math.multiplyExact(firstIndex, cadenceSeconds));
        return !candidate.isBefore(rangeStart) && candidate.isBefore(rangeEnd);
    }

    private static long mix64(long value) {
        long mixed = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94d049bb133111ebL;
        return mixed ^ (mixed >>> 31);
    }

    public enum ConsumerProfile {
        RESIDENTIAL,
        COMMERCIAL,
        INDUSTRIAL
    }

    /** Explicit run parameters; no default zone, cadence, event code, or profile values are assumed. */
    public record GenerationRequest(
            long seed,
            Instant start,
            ZoneId zoneId,
            Duration cadence,
            int sampleCount,
            BigDecimal initialCumulativeKwh,
            String eventCode) {
        public GenerationRequest {
            Objects.requireNonNull(start, "start");
            Objects.requireNonNull(zoneId, "zoneId");
            Objects.requireNonNull(cadence, "cadence");
            Objects.requireNonNull(initialCumulativeKwh, "initialCumulativeKwh");
            Objects.requireNonNull(eventCode, "eventCode");
            if (start.getNano() != 0) {
                throw new IllegalArgumentException("start must align to whole seconds for R12 timestamps");
            }
            if (cadence.isZero() || cadence.isNegative()) {
                throw new IllegalArgumentException("cadence must be positive");
            }
            if (cadence.getNano() != 0) {
                throw new IllegalArgumentException("cadence must use whole seconds for R12 timestamps");
            }
            if (sampleCount < 0) {
                throw new IllegalArgumentException("sampleCount must not be negative");
            }
            if (eventCode.isBlank()) {
                throw new IllegalArgumentException("eventCode must be non-blank; its catalog is caller-owned");
            }
            validateTemporalProjection(start, zoneId, cadence, sampleCount);
        }
    }

    /** One synthetic sample's deterministic input context. */
    public record SampleContext(
            long sampleSeed,
            int ordinal,
            Instant instant,
            Optional<ConsumerProfile> consumerProfile) {
        public SampleContext {
            if (ordinal < 0) {
                throw new IllegalArgumentException("ordinal must not be negative");
            }
            Objects.requireNonNull(instant, "instant");
            Objects.requireNonNull(consumerProfile, "consumerProfile");
        }
    }

    /** Caller-defined, pure measurement profile. Values and any variation are not supplied by P2. */
    @FunctionalInterface
    public interface MeasurementProfile {
        Measurements sample(SampleContext context);
    }

    /**
     * Profile output. `activePowerKw` uses the unapproved kW proposal only for the local energy equation;
     * callers must confirm units before treating generated samples as production R12 data.
     */
    public record Measurements(BigDecimal voltageRms, BigDecimal activePowerKw) {
        public Measurements {
            Objects.requireNonNull(voltageRms, "voltageRms");
            Objects.requireNonNull(activePowerKw, "activePowerKw");
        }
    }
}
