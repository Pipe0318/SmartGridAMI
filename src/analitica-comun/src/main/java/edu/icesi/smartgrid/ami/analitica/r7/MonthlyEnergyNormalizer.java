package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Pure, source-format-neutral normalizer for one device and one calendar month. */
public final class MonthlyEnergyNormalizer {
    private static final MathContext DECIMAL128 = MathContext.DECIMAL128;
    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");

    /**
     * Normalizes a bounded device-month partition. The caller supplies source semantics, reporting zone,
     * topology and boundary observations; this service never reads files or retains state between calls.
     */
    public NormalizationResult normalize(NormalizationRequest request) {
        Objects.requireNonNull(request, "request is required");
        Instant monthStart = request.month().atDay(1).atStartOfDay(request.reportingZone()).toInstant();
        Instant monthEnd = request.month().plusMonths(1).atDay(1).atStartOfDay(request.reportingZone()).toInstant();

        List<RejectedObservation> rejected = new ArrayList<>();
        List<NormalizationRejectionReason> partitionRejections = new ArrayList<>();
        boolean deviceExists = request.meterKind() == MeterKind.SMART_METER
                ? request.topologyIndex().smartMeter(request.deviceId()).isPresent()
                : request.topologyIndex().macroMeter(request.deviceId()).isPresent();
        if (!deviceExists) {
            request.observations().forEach(observation -> rejected.add(new RejectedObservation(
                    observation, NormalizationRejectionReason.DEVICE_NOT_IN_TOPOLOGY)));
            partitionRejections.add(NormalizationRejectionReason.DEVICE_NOT_IN_TOPOLOGY);
            return result(request, List.of(), rejected, partitionRejections, 0, 0);
        }

        List<TopologyAssociation> associations = request.topologyIndex()
                .associationsForMeterDuring(request.deviceId(), monthStart, monthEnd).stream()
                .filter(association -> association.meterKind() == request.meterKind())
                .toList();
        if (associations.isEmpty()) {
            request.observations().forEach(observation -> rejected.add(new RejectedObservation(
                    observation, NormalizationRejectionReason.NO_ACTIVE_TOPOLOGY_ASSOCIATION)));
            partitionRejections.add(NormalizationRejectionReason.NO_ACTIVE_TOPOLOGY_ASSOCIATION);
            return result(request, List.of(), rejected, partitionRejections, 0, 0);
        }

        List<Measure> measures = associations.stream()
                .map(association -> new Measure(association, monthStart, monthEnd))
                .toList();
        EnumSet<QualityFlag> commonFlags = EnumSet.noneOf(QualityFlag.class);
        boolean sourceOrderChanged = sourceOrderChanged(request.observations(), request.reportingZone());
        if (sourceOrderChanged) {
            commonFlags.add(QualityFlag.INPUT_REORDERED);
        }

        List<EnergyObservation> eligible = new ArrayList<>();
        boolean sourceSemanticsInvalid = false;
        for (EnergyObservation observation : request.observations()) {
            if (strategyOf(observation) != request.sourcePolicy().strategy()) {
                rejected.add(new RejectedObservation(observation, NormalizationRejectionReason.STRATEGY_MISMATCH));
                sourceSemanticsInvalid = true;
                continue;
            }
            if (observation.unit() != request.sourcePolicy().sourceUnit()) {
                rejected.add(new RejectedObservation(observation, NormalizationRejectionReason.UNIT_MISMATCH));
                sourceSemanticsInvalid = true;
                continue;
            }
            eligible.add(observation);
        }
        if (sourceSemanticsInvalid) {
            commonFlags.add(QualityFlag.SOURCE_SEMANTICS_UNRESOLVED);
            commonFlags.add(QualityFlag.UNIT_UNRESOLVED);
            measures.forEach(measure -> measure.invalid = true);
        }

        CanonicalObservations canonical = canonicalize(eligible, rejected, measures);
        if (canonical.duplicateCount() > 0) {
            commonFlags.add(QualityFlag.IDENTICAL_DUPLICATE_IGNORED);
        }
        if (canonical.conflictFound()) {
            commonFlags.add(QualityFlag.DUPLICATE_CONFLICT);
            measures.forEach(measure -> measure.invalid = true);
        }
        for (Measure measure : measures) {
            measure.flags.addAll(commonFlags);
        }

        switch (request.sourcePolicy().strategy()) {
            case CUMULATIVE_COUNTER -> normalizeCounters(cast(canonical.observations(), CumulativeReading.class),
                    request, measures, rejected, monthStart, monthEnd);
            case INTERVAL_ENERGY -> normalizeEnergyIntervals(cast(canonical.observations(), IntervalEnergy.class),
                    request, measures, rejected, monthStart, monthEnd);
            case POWER_INTERVAL -> normalizePowerIntervals(cast(canonical.observations(), PowerInterval.class),
                    request, measures, rejected, monthStart, monthEnd);
            case POWER_SAMPLES -> normalizePowerSamples(cast(canonical.observations(), PowerSample.class),
                    request, measures, rejected, monthStart, monthEnd);
            case MONTHLY_AGGREGATE -> normalizeAggregates(cast(canonical.observations(), MonthlyAggregate.class),
                    request, measures, rejected, monthStart, monthEnd);
        }

        List<MonthlyEnergy> energies = measures.stream()
                .map(measure -> toMonthlyEnergy(measure, request))
                .toList();
        return result(request, energies, rejected, partitionRejections,
                canonical.observations().size() + canonical.duplicateCount(), canonical.duplicateCount());
    }

    private static NormalizationResult result(NormalizationRequest request, List<MonthlyEnergy> energies,
                                             List<RejectedObservation> rejected,
                                             List<NormalizationRejectionReason> partitionRejections,
                                             long accepted, long duplicates) {
        NormalizationResult result = new NormalizationResult(request.dataVersion(), request.topology().topologyVersion(),
                request.sourcePolicy().policyVersion(), request.deviceId(), request.meterKind(), request.month(),
                energies, rejected, partitionRejections, accepted, duplicates);
        return result.withProvenance(NormalizationProvenance.issue(result, request.topology(),
                request.reportingZone(), request.r7Policy()));
    }

    private static MonthlyEnergy toMonthlyEnergy(Measure measure, NormalizationRequest request) {
        BigDecimal duration = unionDuration(measure.coveredIntervals);
        BigDecimal coverage = duration.divide(measure.expectedDuration, DECIMAL128).min(BigDecimal.ONE);
        if (duration.signum() == 0) {
            measure.flags.add(QualityFlag.COVERAGE_UNKNOWN);
        }
        if (coverage.compareTo(request.r7Policy().minimumCoverageFraction()) < 0) {
            measure.flags.add(QualityFlag.COVERAGE_INCOMPLETE);
        }
        boolean hasIncompleteFlag = measure.flags.stream().anyMatch(MonthlyEnergyNormalizer::isIncompleteFlag);
        if (measure.invalid) {
            if (measure.flags.stream().noneMatch(MonthlyEnergyNormalizer::isInvalidFlag)) {
                measure.flags.add(QualityFlag.SOURCE_SEMANTICS_UNRESOLVED);
            }
            return new MonthlyEnergy(request.deviceId(), request.meterKind(),
                    request.sourcePolicy().policyVersion(), measure.association.id(),
                    measure.association.transformerId(), request.month(), null, coverage,
                    EnergyQualityStatus.INVALID, measure.flags);
        }
        if (hasIncompleteFlag || coverage.compareTo(request.r7Policy().minimumCoverageFraction()) < 0) {
            if (measure.flags.stream().noneMatch(MonthlyEnergyNormalizer::isIncompleteFlag)) {
                measure.flags.add(QualityFlag.COVERAGE_INCOMPLETE);
            }
            return new MonthlyEnergy(request.deviceId(), request.meterKind(),
                    request.sourcePolicy().policyVersion(), measure.association.id(),
                    measure.association.transformerId(), request.month(), null, coverage,
                    EnergyQualityStatus.INCOMPLETE, measure.flags);
        }
        return new MonthlyEnergy(request.deviceId(), request.meterKind(),
                request.sourcePolicy().policyVersion(), measure.association.id(),
                measure.association.transformerId(), request.month(), measure.energyKwh, coverage,
                EnergyQualityStatus.VALID, measure.flags);
    }

    private static void normalizeCounters(List<CumulativeReading> readings, NormalizationRequest request,
                                          List<Measure> measures, List<RejectedObservation> rejected,
                                          Instant monthStart, Instant monthEnd) {
        List<CumulativeReading> sorted = readings.stream()
                .sorted(Comparator.comparing(CumulativeReading::observedAt)
                        .thenComparing(reading -> reading.phase().ordinal())
                        .thenComparing(CumulativeReading::sourceRecordId))
                .toList();
        Set<String> negativeIds = new HashSet<>();
        for (CumulativeReading reading : sorted) {
            if (reading.registerValue().signum() < 0 && !reading.observedAt().isBefore(monthStart)
                    && !reading.observedAt().isAfter(monthEnd)) {
                rejectInvalid(reading, NormalizationRejectionReason.NEGATIVE_MEASUREMENT,
                        QualityFlag.NEGATIVE_INPUT_ENERGY, rejected, measures);
                negativeIds.add(reading.sourceRecordId());
            }
            if (reading == sorted.getFirst() && reading.rolloversSincePrevious() > 0
                    && !reading.observedAt().isBefore(monthStart) && !reading.observedAt().isAfter(monthEnd)) {
                rejectInvalid(reading, NormalizationRejectionReason.INVALID_ROLLOVER_EVIDENCE,
                        QualityFlag.SOURCE_SEMANTICS_UNRESOLVED, rejected, measures);
            }
        }
        for (int index = 1; index < sorted.size(); index++) {
            CumulativeReading previous = sorted.get(index - 1);
            CumulativeReading current = sorted.get(index);
            Instant start = previous.observedAt();
            Instant end = current.observedAt();
            boolean transitionRelevant = overlaps(start, end, monthStart, monthEnd)
                    || start.equals(end) && !start.isBefore(monthStart) && !start.isAfter(monthEnd);
            if (transitionRelevant && current.transitionFromPrevious() != CounterTransitionKind.ROLLOVER
                    && current.rolloversSincePrevious() > 0) {
                rejectInvalid(current, NormalizationRejectionReason.INVALID_ROLLOVER_EVIDENCE,
                        QualityFlag.SOURCE_SEMANTICS_UNRESOLVED, rejected, measures);
                continue;
            }
            if (current.transitionFromPrevious() == CounterTransitionKind.RESET && start.equals(end)) {
                if (!start.isBefore(monthStart) && !start.isAfter(monthEnd)
                        && previous.phase() == CounterReadingPhase.BEFORE_RESET
                        && current.phase() == CounterReadingPhase.AFTER_RESET) {
                    markFlags(measures, start, end, monthStart, monthEnd, QualityFlag.COUNTER_RESET_SEGMENTED);
                } else if (!start.isBefore(monthStart) && !start.isAfter(monthEnd)) {
                    markIncomplete(measures, start, end, monthStart, monthEnd, QualityFlag.COUNTER_RESET_UNRESOLVED);
                    rejected.add(new RejectedObservation(current, NormalizationRejectionReason.COUNTER_TRANSITION_UNRESOLVED));
                }
                continue;
            }
            if (!overlaps(start, end, monthStart, monthEnd)) {
                continue;
            }
            if (previous.registerValue().signum() < 0 || current.registerValue().signum() < 0) {
                CumulativeReading negative = previous.registerValue().signum() < 0 ? previous : current;
                if (negativeIds.add(negative.sourceRecordId())) {
                    rejectInvalid(negative, NormalizationRejectionReason.NEGATIVE_MEASUREMENT,
                            QualityFlag.NEGATIVE_INPUT_ENERGY, rejected, measures);
                }
                continue;
            }
            if (current.transitionFromPrevious() == CounterTransitionKind.RESET) {
                if (start.equals(end) && previous.phase() == CounterReadingPhase.BEFORE_RESET
                        && current.phase() == CounterReadingPhase.AFTER_RESET) {
                    markFlags(measures, start, end, monthStart, monthEnd, QualityFlag.COUNTER_RESET_SEGMENTED);
                } else {
                    markIncomplete(measures, start, end, monthStart, monthEnd,
                            QualityFlag.COUNTER_RESET_UNRESOLVED);
                    rejected.add(new RejectedObservation(current, NormalizationRejectionReason.COUNTER_TRANSITION_UNRESOLVED));
                }
                continue;
            }
            if (!start.isBefore(end)) {
                markIncomplete(measures, start, end, monthStart, monthEnd,
                        QualityFlag.COUNTER_RESET_UNRESOLVED);
                rejected.add(new RejectedObservation(current, NormalizationRejectionReason.COUNTER_TRANSITION_UNRESOLVED));
                continue;
            }
            if (current.transitionFromPrevious() == CounterTransitionKind.UNKNOWN
                    || current.transitionFromPrevious() == CounterTransitionKind.FIRST) {
                markIncomplete(measures, start, end, monthStart, monthEnd,
                        QualityFlag.COUNTER_RESET_UNRESOLVED);
                rejected.add(new RejectedObservation(current, NormalizationRejectionReason.COUNTER_TRANSITION_UNRESOLVED));
                continue;
            }

            BigDecimal delta;
            if (current.transitionFromPrevious() == CounterTransitionKind.ROLLOVER) {
                Optional<CounterRolloverPolicy> rollover = request.sourcePolicy().rolloverPolicy();
                if (rollover.isEmpty() || current.rolloversSincePrevious() < 1
                        || current.rolloversSincePrevious() > rollover.orElseThrow().maximumRolloversPerTransition()
                        || previous.registerValue().compareTo(rollover.orElseThrow().modulus()) >= 0
                        || current.registerValue().compareTo(rollover.orElseThrow().modulus()) >= 0) {
                    rejectInvalid(current, NormalizationRejectionReason.INVALID_ROLLOVER_EVIDENCE,
                            QualityFlag.SOURCE_SEMANTICS_UNRESOLVED, rejected, measures);
                    continue;
                }
                delta = rollover.orElseThrow().modulus()
                        .multiply(BigDecimal.valueOf(current.rolloversSincePrevious()))
                        .add(current.registerValue()).subtract(previous.registerValue());
                markFlags(measures, start, end, monthStart, monthEnd, QualityFlag.COUNTER_ROLLOVER_APPLIED);
            } else {
                if (current.registerValue().compareTo(previous.registerValue()) < 0) {
                    markIncomplete(measures, start, end, monthStart, monthEnd,
                            QualityFlag.COUNTER_DECREASE_UNEXPLAINED, QualityFlag.COUNTER_RESET_UNRESOLVED);
                    rejected.add(new RejectedObservation(current, NormalizationRejectionReason.UNEXPLAINED_COUNTER_DECREASE));
                    continue;
                }
                delta = current.registerValue().subtract(previous.registerValue());
            }
            assignInterval(start, end, toKwh(delta, current.unit()), current,
                    request, measures, rejected, monthStart, monthEnd, true);
        }
        if (!sorted.isEmpty() && sorted.getFirst().transitionFromPrevious() != CounterTransitionKind.FIRST) {
            CumulativeReading first = sorted.getFirst();
            markIncomplete(measures, first.observedAt(), first.observedAt(), monthStart, monthEnd,
                    QualityFlag.COUNTER_RESET_UNRESOLVED);
        }
    }

    private static void normalizeEnergyIntervals(List<IntervalEnergy> intervals, NormalizationRequest request,
                                                 List<Measure> measures, List<RejectedObservation> rejected,
                                                 Instant monthStart, Instant monthEnd) {
        rejectOverlaps(intervals, measures, rejected, monthStart, monthEnd);
        for (IntervalEnergy interval : intervals) {
            if (!overlaps(interval.startInclusive(), interval.endExclusive(), monthStart, monthEnd)) continue;
            if (interval.energy().signum() < 0) {
                rejectInvalid(interval, NormalizationRejectionReason.NEGATIVE_MEASUREMENT,
                        QualityFlag.NEGATIVE_INPUT_ENERGY, rejected, measures);
                continue;
            }
            assignInterval(interval.startInclusive(), interval.endExclusive(), toKwh(interval.energy(), interval.unit()),
                    interval, request, measures, rejected, monthStart, monthEnd, true);
        }
    }

    private static void normalizePowerIntervals(List<PowerInterval> intervals, NormalizationRequest request,
                                                List<Measure> measures, List<RejectedObservation> rejected,
                                                Instant monthStart, Instant monthEnd) {
        rejectOverlaps(intervals, measures, rejected, monthStart, monthEnd);
        for (PowerInterval interval : intervals) {
            if (!overlaps(interval.startInclusive(), interval.endExclusive(), monthStart, monthEnd)) continue;
            if (interval.averagePower().signum() < 0) {
                rejectInvalid(interval, NormalizationRejectionReason.UNKNOWN_POWER_SIGN,
                        QualityFlag.UNKNOWN_POWER_SIGN, rejected, measures);
                continue;
            }
            BigDecimal hours = durationHours(interval.startInclusive(), interval.endExclusive());
            BigDecimal kwh = toKw(interval.averagePower(), interval.unit()).multiply(hours, DECIMAL128);
            assignInterval(interval.startInclusive(), interval.endExclusive(), kwh,
                    interval, request, measures, rejected, monthStart, monthEnd, true);
        }
    }

    private static void normalizePowerSamples(List<PowerSample> samples, NormalizationRequest request,
                                             List<Measure> measures, List<RejectedObservation> rejected,
                                             Instant monthStart, Instant monthEnd) {
        List<PowerSample> sorted = samples.stream().sorted(Comparator.comparing(PowerSample::observedAt)
                .thenComparing(PowerSample::sourceRecordId)).toList();
        PowerSamplingPolicy sampling = request.sourcePolicy().powerSamplingPolicy().orElseThrow();
        Set<PowerSample> rejectedNegativeSamples = new HashSet<>();
        for (int index = 0; index < sorted.size(); index++) {
            PowerSample sample = sorted.get(index);
            boolean withinMonth = !sample.observedAt().isBefore(monthStart)
                    && sample.observedAt().isBefore(monthEnd);
            boolean closesMonthlySegment = index > 0 && overlaps(
                    sorted.get(index - 1).observedAt(), sample.observedAt(), monthStart, monthEnd);
            boolean opensMonthlySegment = index + 1 < sorted.size() && overlaps(
                    sample.observedAt(), sorted.get(index + 1).observedAt(), monthStart, monthEnd);
            if (sample.power().signum() < 0 && (withinMonth || closesMonthlySegment || opensMonthlySegment)) {
                rejectInvalid(sample, NormalizationRejectionReason.UNKNOWN_POWER_SIGN,
                        QualityFlag.UNKNOWN_POWER_SIGN, rejected, measures);
                rejectedNegativeSamples.add(sample);
            }
        }
        for (int index = 1; index < sorted.size(); index++) {
            PowerSample left = sorted.get(index - 1);
            PowerSample right = sorted.get(index);
            if (!overlaps(left.observedAt(), right.observedAt(), monthStart, monthEnd)) {
                continue;
            }
            if (rejectedNegativeSamples.contains(left) || rejectedNegativeSamples.contains(right)) {
                continue;
            }
            Duration gap = Duration.between(left.observedAt(), right.observedAt());
            if (gap.compareTo(sampling.maximumSampleGap()) > 0) {
                markIncomplete(measures, left.observedAt(), right.observedAt(), monthStart, monthEnd,
                        QualityFlag.COVERAGE_INCOMPLETE);
                rejected.add(new RejectedObservation(right, NormalizationRejectionReason.SAMPLE_GAP_EXCEEDS_POLICY));
                continue;
            }
            for (Measure measure : measures) {
                Instant clippedStart = max(left.observedAt(), monthStart, measure.activeStart);
                Instant clippedEnd = min(right.observedAt(), monthEnd, measure.activeEnd);
                if (!clippedStart.isBefore(clippedEnd)) {
                    continue;
                }
                BigDecimal kwh = integrateSamples(left, right, clippedStart, clippedEnd, sampling.method());
                measure.energyKwh = measure.energyKwh.add(kwh);
                measure.coveredIntervals.add(new TimeRange(clippedStart, clippedEnd));
            }
            markUnassignedSampleSegment(left.observedAt(), right.observedAt(), measures,
                    right, rejected, monthStart, monthEnd);
        }
    }

    private static void normalizeAggregates(List<MonthlyAggregate> aggregates, NormalizationRequest request,
                                            List<Measure> measures, List<RejectedObservation> rejected,
                                            Instant monthStart, Instant monthEnd) {
        List<MonthlyAggregate> monthRows = aggregates.stream().filter(row -> row.month().equals(request.month())).toList();
        aggregates.stream().filter(row -> !row.month().equals(request.month())).forEach(row -> {
            rejected.add(new RejectedObservation(row, NormalizationRejectionReason.MONTH_MISMATCH));
            measures.forEach(measure -> {
                measure.invalid = true;
                measure.flags.add(QualityFlag.SOURCE_SEMANTICS_UNRESOLVED);
            });
        });
        if (monthRows.isEmpty()) {
            return;
        }
        MonthlyAggregate row = monthRows.getFirst();
        if (monthRows.size() > 1) {
            measures.forEach(measure -> {
                measure.invalid = true;
                measure.flags.add(QualityFlag.DUPLICATE_CONFLICT);
            });
            monthRows.forEach(item -> rejected.add(new RejectedObservation(item,
                    NormalizationRejectionReason.LOGICAL_DUPLICATE_CONFLICT)));
            return;
        }
        if (!row.complete()) {
            rejected.add(new RejectedObservation(row, NormalizationRejectionReason.INCOMPLETE_MONTHLY_AGGREGATE));
            measures.forEach(measure -> measure.flags.add(QualityFlag.COVERAGE_INCOMPLETE));
            return;
        }
        if (row.energy().signum() < 0) {
            rejectInvalid(row, NormalizationRejectionReason.NEGATIVE_MEASUREMENT,
                    QualityFlag.NEGATIVE_INPUT_ENERGY, rejected, measures);
            return;
        }
        List<Measure> fullMonthOwners = measures.stream()
                .filter(measure -> !measure.activeStart.isAfter(monthStart) && !measure.activeEnd.isBefore(monthEnd))
                .toList();
        if (fullMonthOwners.size() != 1) {
            rejected.add(new RejectedObservation(row, NormalizationRejectionReason.INTERVAL_CROSSES_ASSOCIATION));
            markIncomplete(measures, monthStart, monthEnd, monthStart, monthEnd, QualityFlag.BOUNDARY_UNALLOCATED);
            return;
        }
        Measure owner = fullMonthOwners.getFirst();
        owner.energyKwh = toKwh(row.energy(), row.unit());
        owner.coveredIntervals.add(new TimeRange(monthStart, monthEnd));
    }

    private static void assignInterval(Instant start, Instant end, BigDecimal kwh,
                                       EnergyObservation source, NormalizationRequest request,
                                       List<Measure> measures, List<RejectedObservation> rejected,
                                       Instant monthStart, Instant monthEnd, boolean rejectBoundary) {
        if (!overlaps(start, end, monthStart, monthEnd)) {
            return;
        }
        if (start.isBefore(monthStart) || end.isAfter(monthEnd)) {
            if (rejectBoundary) {
                rejected.add(new RejectedObservation(source, NormalizationRejectionReason.INTERVAL_CROSSES_MONTH));
            }
            markIncomplete(measures, start, end, monthStart, monthEnd, QualityFlag.BOUNDARY_UNALLOCATED);
            return;
        }
        List<Measure> owners = measures.stream()
                .filter(measure -> !start.isBefore(measure.activeStart) && !end.isAfter(measure.activeEnd))
                .toList();
        if (owners.size() != 1) {
            NormalizationRejectionReason reason = owners.isEmpty()
                    ? NormalizationRejectionReason.INTERVAL_CROSSES_ASSOCIATION
                    : NormalizationRejectionReason.INTERVAL_CROSSES_ASSOCIATION;
            rejected.add(new RejectedObservation(source, reason));
            markIncomplete(measures, start, end, monthStart, monthEnd, QualityFlag.BOUNDARY_UNALLOCATED);
            return;
        }
        Measure owner = owners.getFirst();
        owner.energyKwh = owner.energyKwh.add(kwh);
        owner.coveredIntervals.add(new TimeRange(start, end));
    }

    private static void markUnassignedSampleSegment(Instant start, Instant end, List<Measure> measures,
                                                    EnergyObservation source,
                                                    List<RejectedObservation> rejected,
                                                    Instant monthStart, Instant monthEnd) {
        Instant clippedStart = max(start, monthStart);
        Instant clippedEnd = min(end, monthEnd);
        if (!clippedStart.isBefore(clippedEnd)) {
            return;
        }
        List<TimeRange> covered = measures.stream().map(measure -> new TimeRange(
                max(clippedStart, measure.activeStart), min(clippedEnd, measure.activeEnd)))
                .filter(range -> range.start().isBefore(range.end())).toList();
        if (unionDuration(covered).compareTo(durationSeconds(clippedStart, clippedEnd)) < 0) {
            markIncomplete(measures, clippedStart, clippedEnd, monthStart, monthEnd, QualityFlag.BOUNDARY_UNALLOCATED);
            rejected.add(new RejectedObservation(source, NormalizationRejectionReason.INTERVAL_CROSSES_ASSOCIATION));
        }
    }

    private static void rejectOverlaps(List<? extends EnergyObservation> intervals, List<Measure> measures,
                                       List<RejectedObservation> rejected, Instant monthStart, Instant monthEnd) {
        List<IntervalView> sorted = intervals.stream().map(MonthlyEnergyNormalizer::intervalView)
                .filter(view -> overlaps(view.start(), view.end(), monthStart, monthEnd))
                .sorted(Comparator.comparing(IntervalView::start).thenComparing(IntervalView::end)
                        .thenComparing(view -> view.source().sourceRecordId()))
                .toList();
        Map<String, EnergyObservation> conflicted = new java.util.TreeMap<>();
        List<IntervalView> component = new ArrayList<>();
        Instant componentFurthestEnd = null;
        for (IntervalView current : sorted) {
            if (componentFurthestEnd != null && !current.start().isBefore(componentFurthestEnd)) {
                markOverlappingComponent(component, conflicted);
                component.clear();
                componentFurthestEnd = null;
            }
            component.add(current);
            if (componentFurthestEnd == null || current.end().isAfter(componentFurthestEnd)) {
                componentFurthestEnd = current.end();
            }
        }
        markOverlappingComponent(component, conflicted);
        if (!conflicted.isEmpty()) {
            measures.forEach(measure -> {
                measure.invalid = true;
                measure.flags.add(QualityFlag.INTERVAL_OVERLAP);
            });
            conflicted.values().forEach(source -> rejected.add(new RejectedObservation(source,
                    NormalizationRejectionReason.INTERVAL_OVERLAP)));
        }
    }

    /** Every vertex in a connected interval-overlap component of size &gt; 1 has a conflict. */
    private static void markOverlappingComponent(List<IntervalView> component,
                                                 Map<String, EnergyObservation> conflicted) {
        if (component.size() > 1) {
            component.stream().map(IntervalView::source)
                    .forEach(source -> conflicted.put(source.sourceRecordId(), source));
        }
    }

    private static IntervalView intervalView(EnergyObservation observation) {
        if (observation instanceof IntervalEnergy interval) {
            return new IntervalView(interval.startInclusive(), interval.endExclusive(), observation);
        }
        PowerInterval interval = (PowerInterval) observation;
        return new IntervalView(interval.startInclusive(), interval.endExclusive(), observation);
    }

    private static void rejectInvalid(EnergyObservation observation, NormalizationRejectionReason reason,
                                      QualityFlag flag, List<RejectedObservation> rejected,
                                      List<Measure> measures) {
        rejected.add(new RejectedObservation(observation, reason));
        measures.forEach(measure -> {
            measure.invalid = true;
            measure.flags.add(flag);
        });
    }

    private static void markIncomplete(List<Measure> measures, Instant start, Instant end,
                                       Instant monthStart, Instant monthEnd, QualityFlag... flags) {
        for (Measure measure : measures) {
            if (start.equals(end)) {
                if (!start.isBefore(measure.activeStart) && !start.isAfter(measure.activeEnd)
                        && !start.isBefore(monthStart) && !start.isAfter(monthEnd)) {
                    for (QualityFlag flag : flags) measure.flags.add(flag);
                }
            } else if (overlaps(start, end, measure.activeStart, measure.activeEnd)) {
                for (QualityFlag flag : flags) measure.flags.add(flag);
            }
        }
    }

    private static void markFlags(List<Measure> measures, Instant start, Instant end,
                                  Instant monthStart, Instant monthEnd, QualityFlag... flags) {
        for (Measure measure : measures) {
            boolean hit = start.equals(end)
                    ? !start.isBefore(measure.activeStart) && !start.isAfter(measure.activeEnd)
                    : overlaps(start, end, measure.activeStart, measure.activeEnd);
            if (hit && !start.isBefore(monthStart) && !start.isAfter(monthEnd)) {
                for (QualityFlag flag : flags) measure.flags.add(flag);
            }
        }
    }

    private static BigDecimal integrateSamples(PowerSample left, PowerSample right,
                                               Instant start, Instant end,
                                               PowerIntegrationMethod method) {
        BigDecimal leftKw = toKw(left.power(), left.unit());
        if (method == PowerIntegrationMethod.LEFT_HOLD) {
            return leftKw.multiply(durationHours(start, end), DECIMAL128);
        }
        BigDecimal rightKw = toKw(right.power(), right.unit());
        BigDecimal startKw = interpolatedPower(leftKw, rightKw, left.observedAt(), right.observedAt(), start);
        BigDecimal endKw = interpolatedPower(leftKw, rightKw, left.observedAt(), right.observedAt(), end);
        return startKw.add(endKw).divide(new BigDecimal("2"), DECIMAL128)
                .multiply(durationHours(start, end), DECIMAL128);
    }

    private static BigDecimal interpolatedPower(BigDecimal left, BigDecimal right,
                                                Instant intervalStart, Instant intervalEnd, Instant at) {
        BigDecimal elapsed = durationSeconds(intervalStart, at);
        BigDecimal total = durationSeconds(intervalStart, intervalEnd);
        BigDecimal fraction = elapsed.divide(total, DECIMAL128);
        return left.add(right.subtract(left).multiply(fraction, DECIMAL128));
    }

    private static CanonicalObservations canonicalize(List<EnergyObservation> source,
                                                      List<RejectedObservation> rejected,
                                                      List<Measure> measures) {
        Map<String, EnergyObservation> bySourceId = new HashMap<>();
        Map<String, EnergyObservation> byLogicalKey = new HashMap<>();
        Map<EnergyObservation, NormalizationRejectionReason> conflicts = new HashMap<>();
        List<EnergyObservation> accepted = new ArrayList<>();
        long duplicates = 0;
        for (EnergyObservation observation : source) {
            EnergyObservation priorId = bySourceId.putIfAbsent(observation.sourceRecordId(), observation);
            if (priorId != null) {
                if (sameMeasurement(priorId, observation)) {
                    duplicates++;
                } else {
                    conflicts.putIfAbsent(priorId, NormalizationRejectionReason.SOURCE_ID_CONFLICT);
                    conflicts.putIfAbsent(observation, NormalizationRejectionReason.SOURCE_ID_CONFLICT);
                }
                continue;
            }
            String key = logicalKey(observation);
            EnergyObservation priorLogical = byLogicalKey.putIfAbsent(key, observation);
            if (priorLogical != null) {
                if (sameMeasurement(priorLogical, observation)) {
                    duplicates++;
                } else {
                    conflicts.putIfAbsent(priorLogical, NormalizationRejectionReason.LOGICAL_DUPLICATE_CONFLICT);
                    conflicts.putIfAbsent(observation, NormalizationRejectionReason.LOGICAL_DUPLICATE_CONFLICT);
                }
                continue;
            }
            accepted.add(observation);
        }
        for (Map.Entry<EnergyObservation, NormalizationRejectionReason> conflict : conflicts.entrySet()) {
            rejected.add(new RejectedObservation(conflict.getKey(), conflict.getValue()));
        }
        accepted.removeIf(conflicts::containsKey);
        return new CanonicalObservations(accepted, duplicates, !conflicts.isEmpty());
    }

    private static boolean sameMeasurement(EnergyObservation left, EnergyObservation right) {
        if (left.getClass() != right.getClass() || !left.deviceId().equals(right.deviceId())
                || left.unit() != right.unit()) return false;
        if (left instanceof CumulativeReading a && right instanceof CumulativeReading b) {
            return a.observedAt().equals(b.observedAt()) && a.registerValue().compareTo(b.registerValue()) == 0
                    && a.phase() == b.phase() && a.transitionFromPrevious() == b.transitionFromPrevious()
                    && a.rolloversSincePrevious() == b.rolloversSincePrevious();
        }
        if (left instanceof IntervalEnergy a && right instanceof IntervalEnergy b) {
            return a.startInclusive().equals(b.startInclusive()) && a.endExclusive().equals(b.endExclusive())
                    && a.energy().compareTo(b.energy()) == 0;
        }
        if (left instanceof PowerInterval a && right instanceof PowerInterval b) {
            return a.startInclusive().equals(b.startInclusive()) && a.endExclusive().equals(b.endExclusive())
                    && a.averagePower().compareTo(b.averagePower()) == 0;
        }
        if (left instanceof PowerSample a && right instanceof PowerSample b) {
            return a.observedAt().equals(b.observedAt()) && a.power().compareTo(b.power()) == 0;
        }
        MonthlyAggregate a = (MonthlyAggregate) left;
        MonthlyAggregate b = (MonthlyAggregate) right;
        return a.month().equals(b.month()) && a.energy().compareTo(b.energy()) == 0 && a.complete() == b.complete();
    }

    private static String logicalKey(EnergyObservation observation) {
        if (observation instanceof CumulativeReading reading) {
            return "counter|" + reading.observedAt() + "|" + reading.phase();
        }
        if (observation instanceof IntervalEnergy interval) {
            return "energy-interval|" + interval.startInclusive() + "|" + interval.endExclusive();
        }
        if (observation instanceof PowerInterval interval) {
            return "power-interval|" + interval.startInclusive() + "|" + interval.endExclusive();
        }
        if (observation instanceof PowerSample sample) return "power-sample|" + sample.observedAt();
        return "monthly|" + ((MonthlyAggregate) observation).month();
    }

    private static boolean sourceOrderChanged(List<EnergyObservation> input, ZoneId zone) {
        List<EnergyObservation> sorted = input.stream().sorted(Comparator
                .comparing((EnergyObservation observation) -> observationInstant(observation, zone))
                .thenComparing(EnergyObservation::sourceRecordId)).toList();
        return !input.equals(sorted);
    }

    private static Instant observationInstant(EnergyObservation observation, ZoneId zone) {
        if (observation instanceof CumulativeReading reading) return reading.observedAt();
        if (observation instanceof IntervalEnergy interval) return interval.startInclusive();
        if (observation instanceof PowerInterval interval) return interval.startInclusive();
        if (observation instanceof PowerSample sample) return sample.observedAt();
        return ((MonthlyAggregate) observation).month().atDay(1).atStartOfDay(zone).toInstant();
    }

    private static NormalizationStrategy strategyOf(EnergyObservation observation) {
        if (observation instanceof CumulativeReading) return NormalizationStrategy.CUMULATIVE_COUNTER;
        if (observation instanceof IntervalEnergy) return NormalizationStrategy.INTERVAL_ENERGY;
        if (observation instanceof PowerInterval) return NormalizationStrategy.POWER_INTERVAL;
        if (observation instanceof PowerSample) return NormalizationStrategy.POWER_SAMPLES;
        return NormalizationStrategy.MONTHLY_AGGREGATE;
    }

    private static <T extends EnergyObservation> List<T> cast(List<EnergyObservation> input, Class<T> type) {
        return input.stream().filter(type::isInstance).map(type::cast).toList();
    }

    private static BigDecimal toKwh(BigDecimal value, EnergySourceUnit unit) {
        return unit == EnergySourceUnit.WATT_HOUR ? value.movePointLeft(3) : value;
    }

    private static BigDecimal toKw(BigDecimal value, EnergySourceUnit unit) {
        return unit == EnergySourceUnit.WATT ? value.movePointLeft(3) : value;
    }

    private static BigDecimal durationHours(Instant start, Instant end) {
        return durationSeconds(start, end).divide(SECONDS_PER_HOUR, DECIMAL128);
    }

    private static BigDecimal durationSeconds(Instant start, Instant end) {
        Duration duration = Duration.between(start, end);
        return BigDecimal.valueOf(duration.getSeconds())
                .add(BigDecimal.valueOf(duration.getNano(), 9));
    }

    private static BigDecimal unionDuration(List<TimeRange> ranges) {
        if (ranges.isEmpty()) return BigDecimal.ZERO;
        List<TimeRange> sorted = ranges.stream().sorted(Comparator.comparing(TimeRange::start)
                .thenComparing(TimeRange::end)).toList();
        Instant start = sorted.getFirst().start();
        Instant end = sorted.getFirst().end();
        BigDecimal total = BigDecimal.ZERO;
        for (int index = 1; index < sorted.size(); index++) {
            TimeRange next = sorted.get(index);
            if (!next.start().isAfter(end)) {
                if (next.end().isAfter(end)) end = next.end();
            } else {
                total = total.add(durationSeconds(start, end));
                start = next.start();
                end = next.end();
            }
        }
        return total.add(durationSeconds(start, end));
    }

    private static boolean overlaps(Instant start, Instant end, Instant otherStart, Instant otherEnd) {
        return start.isBefore(otherEnd) && otherStart.isBefore(end);
    }

    private static Instant max(Instant... instants) {
        Instant value = instants[0];
        for (int index = 1; index < instants.length; index++) if (instants[index].isAfter(value)) value = instants[index];
        return value;
    }

    private static Instant min(Instant... instants) {
        Instant value = instants[0];
        for (int index = 1; index < instants.length; index++) if (instants[index].isBefore(value)) value = instants[index];
        return value;
    }

    private static boolean isIncompleteFlag(QualityFlag flag) {
        return flag == QualityFlag.MISSING_MACRO || flag == QualityFlag.MISSING_EXPECTED_SMART_METER
                || flag == QualityFlag.MISSING_EXPECTED_TRANSFORMER || flag == QualityFlag.COUNTER_RESET_UNRESOLVED
                || flag == QualityFlag.COUNTER_DECREASE_UNEXPLAINED || flag == QualityFlag.COVERAGE_INCOMPLETE
                || flag == QualityFlag.COVERAGE_UNKNOWN || flag == QualityFlag.BOUNDARY_UNALLOCATED;
    }

    private static boolean isInvalidFlag(QualityFlag flag) {
        return flag == QualityFlag.DUPLICATE_CONFLICT || flag == QualityFlag.NEGATIVE_INPUT_ENERGY
                || flag == QualityFlag.UNKNOWN_POWER_SIGN || flag == QualityFlag.TOPOLOGY_CONFLICT
                || flag == QualityFlag.TOPOLOGY_ORPHAN || flag == QualityFlag.NON_DECIMAL_INPUT
                || flag == QualityFlag.UNIT_UNRESOLVED || flag == QualityFlag.INTERVAL_OVERLAP
                || flag == QualityFlag.SOURCE_SEMANTICS_UNRESOLVED;
    }

    private static final class Measure {
        private final TopologyAssociation association;
        private final Instant activeStart;
        private final Instant activeEnd;
        private final BigDecimal expectedDuration;
        private final List<TimeRange> coveredIntervals = new ArrayList<>();
        private final EnumSet<QualityFlag> flags = EnumSet.noneOf(QualityFlag.class);
        private BigDecimal energyKwh = BigDecimal.ZERO;
        private boolean invalid;

        private Measure(TopologyAssociation association, Instant monthStart, Instant monthEnd) {
            this.association = association;
            this.activeStart = max(monthStart, association.effectiveFromInclusive());
            this.activeEnd = association.effectiveToExclusive().map(end -> min(monthEnd, end)).orElse(monthEnd);
            this.expectedDuration = durationSeconds(activeStart, activeEnd);
            if (expectedDuration.signum() <= 0) throw new IllegalArgumentException("active association duration must be positive");
        }
    }

    private record TimeRange(Instant start, Instant end) { }
    private record IntervalView(Instant start, Instant end, EnergyObservation source) { }
    private record CanonicalObservations(List<EnergyObservation> observations, long duplicateCount,
                                         boolean conflictFound) { }
}
