package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Stateless circuit-month aggregator that delegates every member calculation to T05. */
public final class CircuitMonthlyBalanceCalculator {
    private final TransformerMonthlyBalanceCalculator transformerCalculator =
            new TransformerMonthlyBalanceCalculator();

    /** Calculates a circuit balance bound to the data/topology/policy envelope of one R7 request. */
    public CircuitMonthlyBalance calculate(CircuitBalanceInput input, R7Request request) {
        Objects.requireNonNull(input, "input is required");
        Objects.requireNonNull(request, "request is required");
        if (input.month().isBefore(request.firstMonth()) || input.month().isAfter(request.lastMonth())) {
            throw new IllegalArgumentException("circuit balance month is outside the R7 request range");
        }
        Set<MonthlyEnergy> requestRows = new HashSet<>(request.monthlyEnergies());
        for (TransformerBalanceInput transformerInput : input.transformerInputs()) {
            List<MonthlyEnergy> energies = new ArrayList<>();
            transformerInput.macroEnergy().ifPresent(energies::add);
            energies.addAll(transformerInput.smartEnergies());
            for (MonthlyEnergy energy : energies) {
                if (!energy.normalizationPolicyVersion().equals(request.normalizationPolicyVersion())) {
                    throw new IllegalArgumentException("circuit member uses a different normalization policy version from the R7 request");
                }
                if (!requestRows.contains(energy)) {
                    throw new IllegalArgumentException("circuit member energy is not part of the supplied R7 request");
                }
            }
        }
        return calculate(input, request.topologyIndex(), request.policy(), request.reportingZone());
    }

    public CircuitMonthlyBalance calculate(CircuitBalanceInput input,
                                           TopologySnapshot topology,
                                           R7Policy policy,
                                           ZoneId reportingZone) {
        return calculate(input, TopologyIndex.forSnapshot(topology), policy, reportingZone);
    }

    /** Calculates with a reusable index associated with the caller's immutable topology snapshot. */
    public CircuitMonthlyBalance calculate(CircuitBalanceInput input,
                                           TopologyIndex topologyIndex,
                                           R7Policy policy,
                                           ZoneId reportingZone) {
        Objects.requireNonNull(input, "input is required");
        Objects.requireNonNull(topologyIndex, "topologyIndex is required");
        Objects.requireNonNull(policy, "policy is required");
        Objects.requireNonNull(reportingZone, "reportingZone is required");
        validateNormalizationVersionConsistency(input);

        EnumSet<QualityFlag> flags = EnumSet.noneOf(QualityFlag.class);
        if (topologyIndex.circuit(input.circuitId()).isEmpty()) {
            flags.add(QualityFlag.TOPOLOGY_ORPHAN);
            return unavailable(input, null, BalanceQualityStatus.INVALID, flags);
        }

        Set<TransformerId> topologyMembers = topologyIndex.transformersForCircuit(input.circuitId()).stream()
                .map(Transformer::id).collect(java.util.stream.Collectors.toSet());
        Set<TransformerId> expectedMembers = new HashSet<>(input.expectedTransformerIds());
        if (!topologyMembers.equals(expectedMembers)) {
            flags.add(QualityFlag.TOPOLOGY_CONFLICT);
            return unavailable(input, null, BalanceQualityStatus.INVALID, flags);
        }

        if (input.expectedTransformerCount() == 0) {
            flags.add(QualityFlag.COVERAGE_UNKNOWN);
            return unavailable(input, null, BalanceQualityStatus.INCOMPLETE, flags);
        }

        if (input.observedTransformerCount() < input.expectedTransformerCount()) {
            flags.add(QualityFlag.MISSING_EXPECTED_TRANSFORMER);
        }

        List<TransformerMonthlyBalance> balances = new ArrayList<>();
        input.transformerInputs().stream()
                .sorted(Comparator.comparing(transformerInput -> transformerInput.transformerId().value()))
                .map(transformerInput -> transformerCalculator.calculate(
                        transformerInput, topologyIndex, policy, reportingZone,
                        transformerInput.expectedSmartMeterIds().isEmpty()
                                ? SmartMeterPopulationEvidence.UNCONFIRMED
                                : SmartMeterPopulationEvidence.NOT_APPLICABLE))
                .forEach(balance -> {
                    balances.add(balance);
                    flags.addAll(balance.qualityFlags());
                });

        if (balances.stream().anyMatch(balance -> balance.qualityStatus() == BalanceQualityStatus.INVALID)) {
            return unavailable(input, null, BalanceQualityStatus.INVALID, flags);
        }

        boolean incompleteMember = balances.stream().anyMatch(balance ->
                balance.qualityStatus() == BalanceQualityStatus.INCOMPLETE
                        || balance.qualityStatus() == BalanceQualityStatus.EMPTY_POPULATION);
        if (balances.stream().anyMatch(balance -> balance.qualityStatus() == BalanceQualityStatus.EMPTY_POPULATION)) {
            flags.add(QualityFlag.COVERAGE_UNKNOWN);
        }

        BigDecimal coverage = circuitCoverage(input, balances);
        if (coverage == null) {
            flags.add(QualityFlag.COVERAGE_UNKNOWN);
        } else if (coverage.compareTo(policy.minimumCoverageFraction()) < 0) {
            flags.add(QualityFlag.COVERAGE_INCOMPLETE);
        }

        if (input.observedTransformerCount() != input.expectedTransformerCount()
                || incompleteMember || coverage == null
                || coverage.compareTo(policy.minimumCoverageFraction()) < 0) {
            if (flags.stream().noneMatch(CircuitMonthlyBalanceCalculator::isIncompleteFlag)) {
                flags.add(QualityFlag.COVERAGE_UNKNOWN);
            }
            return unavailable(input, coverage, BalanceQualityStatus.INCOMPLETE, flags);
        }

        BigDecimal macroKwh = balances.stream().map(TransformerMonthlyBalance::macroKwh)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal smartKwh = balances.stream().map(TransformerMonthlyBalance::smartKwh)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal lossKwh = macroKwh.subtract(smartKwh);

        if (macroKwh.signum() < 0 || smartKwh.signum() < 0) {
            flags.add(QualityFlag.NEGATIVE_INPUT_ENERGY);
            return unavailable(input, coverage, BalanceQualityStatus.INVALID, flags);
        }

        if (macroKwh.signum() == 0) {
            flags.add(QualityFlag.ZERO_MACRO_INPUT);
            if (smartKwh.signum() > 0) {
                flags.add(QualityFlag.NEGATIVE_RESIDUAL);
                flags.add(QualityFlag.REVIEW_REQUIRED);
            }
            return result(input, macroKwh, smartKwh, lossKwh, null, coverage,
                    BalanceQualityStatus.ZERO_MACRO, flags);
        }

        BigDecimal lossPct = BalanceMath.percentage(lossKwh, macroKwh, policy);
        if (lossKwh.signum() < 0) {
            flags.add(QualityFlag.NEGATIVE_RESIDUAL);
            flags.add(QualityFlag.REVIEW_REQUIRED);
        }
        boolean reviewRequired = flags.contains(QualityFlag.REVIEW_REQUIRED)
                || flags.contains(QualityFlag.NEGATIVE_RESIDUAL)
                || flags.contains(QualityFlag.ZERO_MACRO_INPUT);
        if (reviewRequired) {
            flags.add(QualityFlag.REVIEW_REQUIRED);
        }
        return result(input, macroKwh, smartKwh, lossKwh, lossPct, coverage,
                reviewRequired ? BalanceQualityStatus.REVIEW_REQUIRED : BalanceQualityStatus.VALID, flags);
    }

    private static void validateNormalizationVersionConsistency(CircuitBalanceInput input) {
        Set<NormalizationPolicyVersion> versions = new HashSet<>();
        for (TransformerBalanceInput transformerInput : input.transformerInputs()) {
            transformerInput.macroEnergy().ifPresent(energy -> versions.add(energy.normalizationPolicyVersion()));
            transformerInput.smartEnergies().forEach(energy -> versions.add(energy.normalizationPolicyVersion()));
        }
        if (versions.size() > 1) {
            throw new IllegalArgumentException("all transformer inputs in a circuit balance must use the same normalization policy version");
        }
    }

    private static BigDecimal circuitCoverage(CircuitBalanceInput input,
                                              List<TransformerMonthlyBalance> balances) {
        if (balances.size() != input.expectedTransformerCount()
                || balances.stream().anyMatch(balance -> balance.coverageFraction() == null
                || balance.qualityStatus() == BalanceQualityStatus.EMPTY_POPULATION)) {
            return null;
        }
        return balances.stream().map(TransformerMonthlyBalance::coverageFraction)
                .min(BigDecimal::compareTo).orElse(null);
    }

    private static boolean isIncompleteFlag(QualityFlag flag) {
        return flag == QualityFlag.MISSING_MACRO
                || flag == QualityFlag.MISSING_EXPECTED_SMART_METER
                || flag == QualityFlag.MISSING_EXPECTED_TRANSFORMER
                || flag == QualityFlag.COUNTER_RESET_UNRESOLVED
                || flag == QualityFlag.COUNTER_DECREASE_UNEXPLAINED
                || flag == QualityFlag.COVERAGE_INCOMPLETE
                || flag == QualityFlag.COVERAGE_UNKNOWN
                || flag == QualityFlag.BOUNDARY_UNALLOCATED;
    }

    private static CircuitMonthlyBalance unavailable(CircuitBalanceInput input,
                                                     BigDecimal coverage,
                                                     BalanceQualityStatus status,
                                                     Set<QualityFlag> flags) {
        return result(input, null, null, null, null, coverage, status, flags);
    }

    private static CircuitMonthlyBalance result(CircuitBalanceInput input,
                                                BigDecimal macroKwh,
                                                BigDecimal smartKwh,
                                                BigDecimal lossKwh,
                                                BigDecimal lossPct,
                                                BigDecimal coverage,
                                                BalanceQualityStatus status,
                                                Set<QualityFlag> flags) {
        return new CircuitMonthlyBalance(input.circuitId(), input.month(), macroKwh, smartKwh,
                lossKwh, lossPct, input.expectedTransformerCount(), input.observedTransformerCount(),
                coverage, status, flags, EnergyClassification.NOT_EVALUABLE);
    }
}
