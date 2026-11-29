package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Cálculo puro y sin estado compartido del balance mensual de un transformador. */
public final class TransformerMonthlyBalanceCalculator {
    public TransformerMonthlyBalance calculate(TransformerBalanceInput input,
                                               TopologySnapshot topology,
                                               R7Policy policy,
                                               ZoneId reportingZone) {
        Objects.requireNonNull(input, "input is required");
        SmartMeterPopulationEvidence evidence = input.expectedSmartMeterIds().isEmpty()
                ? SmartMeterPopulationEvidence.UNCONFIRMED
                : SmartMeterPopulationEvidence.NOT_APPLICABLE;
        return calculate(input, topology, policy, reportingZone, evidence);
    }

    public TransformerMonthlyBalance calculate(TransformerBalanceInput input,
                                               TopologySnapshot topology,
                                               R7Policy policy,
                                               ZoneId reportingZone,
                                               SmartMeterPopulationEvidence populationEvidence) {
        return calculate(input, TopologyIndex.forSnapshot(topology), policy, reportingZone, populationEvidence);
    }

    /** Calculates with a reusable index associated with the caller's immutable topology snapshot. */
    public TransformerMonthlyBalance calculate(TransformerBalanceInput input,
                                               TopologyIndex topologyIndex,
                                               R7Policy policy,
                                               ZoneId reportingZone,
                                               SmartMeterPopulationEvidence populationEvidence) {
        Objects.requireNonNull(input, "input is required");
        Objects.requireNonNull(topologyIndex, "topologyIndex is required");
        Objects.requireNonNull(policy, "policy is required");
        Objects.requireNonNull(reportingZone, "reportingZone is required");
        Objects.requireNonNull(populationEvidence, "populationEvidence is required");
        validatePopulationEvidence(input, populationEvidence);
        validateNormalizationVersionConsistency(input);

        EnumSet<QualityFlag> flags = EnumSet.noneOf(QualityFlag.class);
        List<MonthlyEnergy> allEnergies = allEnergies(input);
        allEnergies.forEach(energy -> flags.addAll(energy.qualityFlags()));

        TopologyAssessment topologyAssessment = assessTopology(input, topologyIndex, reportingZone);
        flags.addAll(topologyAssessment.flags());
        if (hasTopologyError(flags)) {
            return unavailable(input, null, BalanceQualityStatus.INVALID, flags);
        }

        boolean emptyPopulation = input.expectedSmartMeterIds().isEmpty();
        boolean populationIsUnconfirmed = emptyPopulation
                && populationEvidence == SmartMeterPopulationEvidence.UNCONFIRMED;
        if (populationIsUnconfirmed) {
            flags.add(QualityFlag.NO_ASSOCIATED_SMART_METERS);
            flags.add(QualityFlag.COVERAGE_UNKNOWN);
        }

        Optional<MonthlyEnergy> macro = input.macroEnergy();
        if (macro.isEmpty()) {
            flags.add(QualityFlag.MISSING_MACRO);
        }
        if (input.observedSmartMeterCount() < input.expectedSmartMeterCount()) {
            flags.add(QualityFlag.MISSING_EXPECTED_SMART_METER);
        }

        boolean invalidEnergy = allEnergies.stream().anyMatch(e -> e.qualityStatus() == EnergyQualityStatus.INVALID);
        if (invalidEnergy || hasInvalidEnergyFlag(flags)) {
            return unavailable(input, null, BalanceQualityStatus.INVALID, flags);
        }

        BigDecimal coverage = completePopulationCoverage(input);
        boolean incompleteEnergy = allEnergies.stream().anyMatch(e -> e.qualityStatus() == EnergyQualityStatus.INCOMPLETE);
        if (coverage == null) {
            flags.add(QualityFlag.COVERAGE_UNKNOWN);
        } else if (coverage.compareTo(policy.minimumCoverageFraction()) < 0) {
            flags.add(QualityFlag.COVERAGE_INCOMPLETE);
        }

        boolean missingRequiredInput = macro.isEmpty()
                || input.observedSmartMeterCount() != input.expectedSmartMeterCount();
        if (incompleteEnergy || missingRequiredInput || coverage == null
                || coverage.compareTo(policy.minimumCoverageFraction()) < 0
                || hasUnallocatedTopologyBoundary(flags) || populationIsUnconfirmed) {
            return unavailable(input, coverage, BalanceQualityStatus.INCOMPLETE, flags);
        }

        BigDecimal macroKwh = macro.orElseThrow().energyKwh();
        BigDecimal smartKwh = sumSmartEnergy(input.smartEnergies());
        BigDecimal lossKwh = macroKwh.subtract(smartKwh);

        if (emptyPopulation) {
            flags.add(QualityFlag.NO_ASSOCIATED_SMART_METERS);
            if (macroKwh.signum() == 0) {
                flags.add(QualityFlag.ZERO_MACRO_INPUT);
                return new TransformerMonthlyBalance(input.transformerId(), input.circuitId(), input.month(),
                        macroKwh, BigDecimal.ZERO, lossKwh, null,
                        input.expectedSmartMeterCount(), input.observedSmartMeterCount(), coverage,
                        BalanceQualityStatus.EMPTY_POPULATION, flags, EnergyClassification.NOT_EVALUABLE);
            }
            BigDecimal lossPct = percentage(lossKwh, macroKwh, policy);
            return new TransformerMonthlyBalance(input.transformerId(), input.circuitId(), input.month(),
                    macroKwh, BigDecimal.ZERO, lossKwh, lossPct,
                    input.expectedSmartMeterCount(), input.observedSmartMeterCount(), coverage,
                    BalanceQualityStatus.EMPTY_POPULATION, flags, EnergyClassification.NOT_EVALUABLE);
        }

        if (macroKwh.signum() == 0) {
            flags.add(QualityFlag.ZERO_MACRO_INPUT);
            if (smartKwh.signum() > 0) {
                flags.add(QualityFlag.NEGATIVE_RESIDUAL);
                flags.add(QualityFlag.REVIEW_REQUIRED);
            }
            return new TransformerMonthlyBalance(input.transformerId(), input.circuitId(), input.month(),
                    macroKwh, smartKwh, lossKwh, null,
                    input.expectedSmartMeterCount(), input.observedSmartMeterCount(), coverage,
                    BalanceQualityStatus.ZERO_MACRO, flags, EnergyClassification.NOT_EVALUABLE);
        }

        BigDecimal lossPct = percentage(lossKwh, macroKwh, policy);
        if (lossKwh.signum() < 0) {
            flags.add(QualityFlag.NEGATIVE_RESIDUAL);
            flags.add(QualityFlag.REVIEW_REQUIRED);
            return new TransformerMonthlyBalance(input.transformerId(), input.circuitId(), input.month(),
                    macroKwh, smartKwh, lossKwh, lossPct,
                    input.expectedSmartMeterCount(), input.observedSmartMeterCount(), coverage,
                    BalanceQualityStatus.REVIEW_REQUIRED, flags, EnergyClassification.NOT_EVALUABLE);
        }

        return new TransformerMonthlyBalance(input.transformerId(), input.circuitId(), input.month(),
                macroKwh, smartKwh, lossKwh, lossPct,
                input.expectedSmartMeterCount(), input.observedSmartMeterCount(), coverage,
                BalanceQualityStatus.VALID, flags, EnergyClassification.NOT_EVALUABLE);
    }

    private static void validatePopulationEvidence(TransformerBalanceInput input,
                                                   SmartMeterPopulationEvidence evidence) {
        boolean empty = input.expectedSmartMeterIds().isEmpty();
        if (empty && evidence == SmartMeterPopulationEvidence.NOT_APPLICABLE) {
            throw new IllegalArgumentException("empty smart-meter population requires explicit evidence state");
        }
        if (!empty && evidence != SmartMeterPopulationEvidence.NOT_APPLICABLE) {
            throw new IllegalArgumentException("empty-population evidence is only valid when no smart meters are expected");
        }
    }

    private static void validateNormalizationVersionConsistency(TransformerBalanceInput input) {
        HashSet<NormalizationPolicyVersion> versions = new HashSet<>();
        input.macroEnergy().ifPresent(energy -> versions.add(energy.normalizationPolicyVersion()));
        input.smartEnergies().forEach(energy -> versions.add(energy.normalizationPolicyVersion()));
        if (versions.size() > 1) {
            throw new IllegalArgumentException("all monthly energies in a transformer balance must use the same normalization policy version");
        }
    }

    private static List<MonthlyEnergy> allEnergies(TransformerBalanceInput input) {
        List<MonthlyEnergy> result = new ArrayList<>();
        input.macroEnergy().ifPresent(result::add);
        result.addAll(input.smartEnergies());
        result.sort(Comparator.comparing((MonthlyEnergy energy) -> energy.meterKind().name())
                .thenComparing(energy -> energy.deviceId().value())
                .thenComparing(energy -> energy.topologyAssociationId().value()));
        return result;
    }

    private static TopologyAssessment assessTopology(TransformerBalanceInput input, TopologyIndex topologyIndex,
                                                     ZoneId reportingZone) {
        EnumSet<QualityFlag> flags = EnumSet.noneOf(QualityFlag.class);
        Optional<Transformer> transformer = topologyIndex.transformer(input.transformerId());
        if (transformer.isEmpty()) {
            flags.add(QualityFlag.TOPOLOGY_ORPHAN);
            return new TopologyAssessment(flags);
        }
        if (!transformer.orElseThrow().circuitId().equals(input.circuitId())) {
            flags.add(QualityFlag.TOPOLOGY_CONFLICT);
        }

        InstantRange month = monthRange(input.month(), reportingZone);
        List<TopologyAssociation> activeAssociations = topologyIndex.associationsForTransformerDuring(
                input.transformerId(), month.start(), month.end());
        List<TopologyAssociation> macroAssociations = activeAssociations.stream()
                .filter(a -> a.meterKind() == MeterKind.TRANSFORMER_MACRO_METER)
                .toList();
        if (macroAssociations.isEmpty()) {
            flags.add(QualityFlag.TOPOLOGY_CONFLICT);
        } else if (macroAssociations.size() > 1) {
            flags.add(QualityFlag.BOUNDARY_UNALLOCATED);
        }

        Set<MeterId> activeSmartIds = new HashSet<>();
        List<TopologyAssociation> activeSmartAssociations = activeAssociations.stream()
                .filter(a -> a.meterKind() == MeterKind.SMART_METER)
                .toList();
        activeSmartAssociations.forEach(a -> activeSmartIds.add(a.meterId()));
        if (!activeSmartIds.equals(new HashSet<>(input.expectedSmartMeterIds()))) {
            flags.add(QualityFlag.TOPOLOGY_CONFLICT);
        }
        if (hasMultipleAssociationsForSameMeter(activeSmartAssociations)) {
            flags.add(QualityFlag.BOUNDARY_UNALLOCATED);
        }
        for (MeterId expectedId : input.expectedSmartMeterIds()) {
            if (topologyIndex.smartMeter(expectedId).isEmpty()) {
                flags.add(QualityFlag.TOPOLOGY_ORPHAN);
            }
        }
        input.macroEnergy().ifPresent(energy -> validateEnergyAssociation(energy, topologyIndex, month, flags));
        input.smartEnergies().forEach(energy -> validateEnergyAssociation(energy, topologyIndex, month, flags));

        if (input.macroEnergy().isPresent() && macroAssociations.size() == 1
                && !macroAssociations.getFirst().id().equals(input.macroEnergy().orElseThrow().topologyAssociationId())) {
            flags.add(QualityFlag.TOPOLOGY_CONFLICT);
        }
        return new TopologyAssessment(flags);
    }

    private static void validateEnergyAssociation(MonthlyEnergy energy, TopologyIndex topologyIndex,
                                                  InstantRange month, Set<QualityFlag> flags) {
        Optional<TopologyAssociation> association = topologyIndex.association(energy.topologyAssociationId());
        if (association.isEmpty()) {
            flags.add(QualityFlag.TOPOLOGY_ORPHAN);
            return;
        }
        TopologyAssociation actual = association.orElseThrow();
        if (!actual.meterId().equals(energy.deviceId()) || actual.meterKind() != energy.meterKind()
                || !actual.transformerId().equals(energy.transformerId())
                || !actual.intersects(month.start(), month.end())) {
            flags.add(QualityFlag.TOPOLOGY_CONFLICT);
        }
    }

    private static boolean hasMultipleAssociationsForSameMeter(List<TopologyAssociation> associations) {
        return associations.stream().map(TopologyAssociation::meterId).distinct().count() < associations.size();
    }

    private static InstantRange monthRange(YearMonth month, ZoneId reportingZone) {
        return new InstantRange(month.atDay(1).atStartOfDay(reportingZone).toInstant(),
                month.plusMonths(1).atDay(1).atStartOfDay(reportingZone).toInstant());
    }

    private static BigDecimal completePopulationCoverage(TransformerBalanceInput input) {
        if (input.macroEnergy().isEmpty()
                || input.observedSmartMeterCount() != input.expectedSmartMeterCount()) {
            return null;
        }
        List<MonthlyEnergy> energies = allEnergies(input);
        if (energies.isEmpty() || energies.stream().anyMatch(energy -> energy.coverageFraction() == null)) {
            return null;
        }
        return energies.stream().map(MonthlyEnergy::coverageFraction).min(BigDecimal::compareTo).orElse(null);
    }

    private static BigDecimal sumSmartEnergy(List<MonthlyEnergy> energies) {
        return energies.stream()
                .sorted(Comparator.comparing((MonthlyEnergy energy) -> energy.deviceId().value())
                        .thenComparing(energy -> energy.topologyAssociationId().value()))
                .map(MonthlyEnergy::energyKwh)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal percentage(BigDecimal lossKwh, BigDecimal macroKwh, R7Policy policy) {
        return BalanceMath.percentage(lossKwh, macroKwh, policy);
    }

    private static boolean hasTopologyError(Set<QualityFlag> flags) {
        return flags.contains(QualityFlag.TOPOLOGY_CONFLICT) || flags.contains(QualityFlag.TOPOLOGY_ORPHAN);
    }

    private static boolean hasInvalidEnergyFlag(Set<QualityFlag> flags) {
        return flags.contains(QualityFlag.DUPLICATE_CONFLICT)
                || flags.contains(QualityFlag.NEGATIVE_INPUT_ENERGY)
                || flags.contains(QualityFlag.UNKNOWN_POWER_SIGN)
                || flags.contains(QualityFlag.NON_DECIMAL_INPUT)
                || flags.contains(QualityFlag.UNIT_UNRESOLVED)
                || flags.contains(QualityFlag.INTERVAL_OVERLAP)
                || flags.contains(QualityFlag.SOURCE_SEMANTICS_UNRESOLVED);
    }

    private static boolean hasUnallocatedTopologyBoundary(Set<QualityFlag> flags) {
        return flags.contains(QualityFlag.BOUNDARY_UNALLOCATED);
    }

    private static TransformerMonthlyBalance unavailable(TransformerBalanceInput input,
                                                         BigDecimal coverage,
                                                         BalanceQualityStatus status,
                                                         Set<QualityFlag> flags) {
        return new TransformerMonthlyBalance(input.transformerId(), input.circuitId(), input.month(),
                null, null, null, null,
                input.expectedSmartMeterCount(), input.observedSmartMeterCount(), coverage,
                status, flags, EnergyClassification.NOT_EVALUABLE);
    }

    private record TopologyAssessment(Set<QualityFlag> flags) { }
    private record InstantRange(java.time.Instant start, java.time.Instant end) { }
}
