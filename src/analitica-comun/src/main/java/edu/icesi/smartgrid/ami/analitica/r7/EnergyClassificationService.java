package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Classifies the transformer and circuit balances in one versioned R7 result.
 * It is stateless: each invocation evaluates complete calendar-month series
 * using the policy and topology carried by the matching request.
 */
public final class EnergyClassificationService {
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final Set<QualityFlag> NON_EVALUABLE_FLAGS = Set.of(
            QualityFlag.COVERAGE_INCOMPLETE,
            QualityFlag.COVERAGE_UNKNOWN,
            QualityFlag.MISSING_MACRO,
            QualityFlag.MISSING_EXPECTED_SMART_METER,
            QualityFlag.MISSING_EXPECTED_TRANSFORMER,
            QualityFlag.NEGATIVE_RESIDUAL,
            QualityFlag.REVIEW_REQUIRED,
            QualityFlag.ZERO_MACRO_INPUT,
            QualityFlag.NO_ASSOCIATED_SMART_METERS,
            QualityFlag.PARTIAL_DIAGNOSTIC_ONLY,
            QualityFlag.TOPOLOGY_CONFLICT,
            QualityFlag.TOPOLOGY_ORPHAN,
            QualityFlag.BOUNDARY_UNALLOCATED,
            QualityFlag.COUNTER_RESET_UNRESOLVED,
            QualityFlag.COUNTER_DECREASE_UNEXPLAINED);

    /**
     * Returns a new result with classifications for every topology entity and
     * every month in the requested range. Missing entity-month results are
     * represented as incomplete and break the corresponding streak.
     *
     * @throws IllegalArgumentException if the result and request do not share
     *         the same versioned calculation context or contain foreign entities
     */
    public R7Result classify(R7Result balances, R7Request request) {
        Objects.requireNonNull(balances, "balances is required");
        Objects.requireNonNull(request, "request is required");
        validateVersionedContext(balances, request);

        Map<TransformerId, Map<YearMonth, TransformerMonthlyBalance>> transformerRows =
                indexTransformerRows(balances.transformerBalances(), request.topologyIndex());
        Map<CircuitId, Map<YearMonth, CircuitMonthlyBalance>> circuitRows =
                indexCircuitRows(balances.circuitBalances(), request.topologyIndex());

        List<TransformerMonthlyBalance> classifiedTransformers = new ArrayList<>();
        request.topologyIndex().transformersOrdered().stream()
                .forEach(transformer -> {
                    List<TransformerMonthlyBalance> entityRows = new ArrayList<>(
                            transformerRows.getOrDefault(transformer.id(), Map.of()).values());
                    classifiedTransformers.addAll(classifySeries(
                            entityRows,
                            request.firstMonth(),
                            request.lastMonth(),
                            request.policy(),
                            month -> missingTransformerBalance(transformer, month, request),
                            TransformerMonthlyBalance::month,
                            TransformerMonthlyBalance::macroKwh,
                            TransformerMonthlyBalance::lossKwh,
                            TransformerMonthlyBalance::coverageFraction,
                            TransformerMonthlyBalance::qualityStatus,
                            TransformerMonthlyBalance::qualityFlags,
                            EnergyClassificationService::withClassification));
                });

        List<CircuitMonthlyBalance> classifiedCircuits = new ArrayList<>();
        request.topologyIndex().circuitsOrdered().stream()
                .forEach(circuit -> {
                    List<CircuitMonthlyBalance> entityRows = new ArrayList<>(
                            circuitRows.getOrDefault(circuit.id(), Map.of()).values());
                    classifiedCircuits.addAll(classifySeries(
                            entityRows,
                            request.firstMonth(),
                            request.lastMonth(),
                            request.policy(),
                            month -> missingCircuitBalance(circuit.id(), month, request),
                            CircuitMonthlyBalance::month,
                            CircuitMonthlyBalance::macroKwh,
                            CircuitMonthlyBalance::lossKwh,
                            CircuitMonthlyBalance::coverageFraction,
                            CircuitMonthlyBalance::qualityStatus,
                            CircuitMonthlyBalance::qualityFlags,
                            EnergyClassificationService::withClassification));
                });

        return new R7Result(balances.dataVersion(), balances.topologyVersion(),
                balances.normalizationPolicyVersion(), balances.policyVersion(),
                balances.reportingZone(), balances.firstMonth(), balances.lastMonth(),
                classifiedTransformers, classifiedCircuits);
    }

    private static void validateVersionedContext(R7Result balances, R7Request request) {
        if (!balances.dataVersion().equals(request.dataVersion())) {
            throw new IllegalArgumentException("result dataVersion does not match the R7 request");
        }
        if (!balances.topologyVersion().equals(request.topologyVersion())
                || !balances.topologyVersion().equals(request.topology().topologyVersion())) {
            throw new IllegalArgumentException("result topologyVersion does not match the R7 request topology");
        }
        if (!balances.normalizationPolicyVersion().equals(request.normalizationPolicyVersion())) {
            throw new IllegalArgumentException("result normalizationPolicyVersion does not match the R7 request");
        }
        if (!balances.policyVersion().equals(request.policy().policyVersion())) {
            throw new IllegalArgumentException("result policyVersion does not match the R7 request policy");
        }
        if (!balances.reportingZone().equals(request.reportingZone())
                || !balances.firstMonth().equals(request.firstMonth())
                || !balances.lastMonth().equals(request.lastMonth())) {
            throw new IllegalArgumentException("result range and reporting zone must match the R7 request");
        }
    }

    private static Map<TransformerId, Map<YearMonth, TransformerMonthlyBalance>> indexTransformerRows(
            List<TransformerMonthlyBalance> rows, TopologyIndex topologyIndex) {
        Map<TransformerId, Map<YearMonth, TransformerMonthlyBalance>> indexed = new HashMap<>();
        for (TransformerMonthlyBalance row : rows) {
            Transformer expected = topologyIndex.transformer(row.transformerId()).orElse(null);
            if (expected == null) {
                throw new IllegalArgumentException("result contains a transformer absent from the request topology: "
                        + row.transformerId().value());
            }
            if (!expected.circuitId().equals(row.circuitId())) {
                throw new IllegalArgumentException("transformer result belongs to a different circuit than the request topology");
            }
            putUniqueMonth(indexed.computeIfAbsent(row.transformerId(), ignored -> new HashMap<>()),
                    row.month(), row);
        }
        return indexed;
    }

    private static Map<CircuitId, Map<YearMonth, CircuitMonthlyBalance>> indexCircuitRows(
            List<CircuitMonthlyBalance> rows, TopologyIndex topologyIndex) {
        Map<CircuitId, Map<YearMonth, CircuitMonthlyBalance>> indexed = new HashMap<>();
        for (CircuitMonthlyBalance row : rows) {
            if (topologyIndex.circuit(row.circuitId()).isEmpty()) {
                throw new IllegalArgumentException("result contains a circuit absent from the request topology: "
                        + row.circuitId().value());
            }
            putUniqueMonth(indexed.computeIfAbsent(row.circuitId(), ignored -> new HashMap<>()),
                    row.month(), row);
        }
        return indexed;
    }

    private static <T> void putUniqueMonth(Map<YearMonth, T> rows, YearMonth month, T row) {
        if (rows.putIfAbsent(month, row) != null) {
            throw new IllegalArgumentException("duplicate entity/month balance");
        }
    }

    private static <T> List<T> classifySeries(
            List<T> rows,
            YearMonth firstMonth,
            YearMonth lastMonth,
            R7Policy policy,
            Function<YearMonth, T> missingRow,
            Function<T, YearMonth> monthOf,
            Function<T, BigDecimal> macroOf,
            Function<T, BigDecimal> lossOf,
            Function<T, BigDecimal> coverageOf,
            Function<T, BalanceQualityStatus> qualityOf,
            Function<T, Set<QualityFlag>> flagsOf,
            BiFunction<T, EnergyClassification, T> withClassification) {
        Map<YearMonth, T> byMonth = new HashMap<>();
        for (T row : rows) {
            if (byMonth.putIfAbsent(monthOf.apply(row), row) != null) {
                throw new IllegalArgumentException("duplicate entity/month balance");
            }
        }

        List<T> classified = new ArrayList<>();
        int consecutiveAboveThreshold = 0;
        YearMonth month = firstMonth;
        while (true) {
            T row = byMonth.get(month);
            if (row == null) {
                row = missingRow.apply(month);
            }

            ClassificationDecision decision = classifyBalance(macroOf.apply(row), lossOf.apply(row),
                    coverageOf.apply(row), qualityOf.apply(row), flagsOf.apply(row), policy,
                    consecutiveAboveThreshold);
            consecutiveAboveThreshold = decision.consecutiveMonths();
            classified.add(withClassification.apply(row, decision.classification()));

            if (month.equals(lastMonth)) {
                break;
            }
            month = month.plusMonths(1);
        }
        return List.copyOf(classified);
    }

    static ClassificationDecision classifyBalance(BigDecimal macro, BigDecimal loss, BigDecimal coverage,
                                                    BalanceQualityStatus qualityStatus,
                                                    Set<QualityFlag> qualityFlags,
                                                    R7Policy policy, int previousConsecutiveMonths) {
        Objects.requireNonNull(policy, "policy is required");
        if (previousConsecutiveMonths < 0) {
            throw new IllegalArgumentException("previousConsecutiveMonths cannot be negative");
        }
        if (!evaluable(macro, loss, coverage, qualityStatus, qualityFlags,
                policy.minimumCoverageFraction())) {
            return new ClassificationDecision(EnergyClassification.NOT_EVALUABLE, 0);
        }
        if (reachesThreshold(macro, loss, policy.lossThresholdPct())) {
            int nextStreak = Math.addExact(previousConsecutiveMonths, 1);
            return new ClassificationDecision(nextStreak >= policy.consecutiveMonths()
                    ? EnergyClassification.CRITICAL : EnergyClassification.WATCH, nextStreak);
        }
        return new ClassificationDecision(EnergyClassification.NORMAL, 0);
    }

    private static boolean evaluable(BigDecimal macro, BigDecimal loss, BigDecimal coverage,
                                     BalanceQualityStatus qualityStatus,
                                     Set<QualityFlag> qualityFlags,
                                     BigDecimal minimumCoverageFraction) {
        return qualityStatus == BalanceQualityStatus.VALID
                && macro != null && macro.signum() > 0
                && loss != null && loss.signum() >= 0
                && coverage != null && coverage.compareTo(minimumCoverageFraction) >= 0
                && qualityFlags.stream().noneMatch(NON_EVALUABLE_FLAGS::contains);
    }

    private static boolean reachesThreshold(BigDecimal macroKwh, BigDecimal lossKwh,
                                            BigDecimal lossThresholdPct) {
        return lossKwh.multiply(ONE_HUNDRED)
                .compareTo(lossThresholdPct.multiply(macroKwh)) >= 0;
    }

    static TransformerMonthlyBalance missingTransformerBalance(
            Transformer transformer, YearMonth month, R7Request request) {
        Instant monthStart = month.atDay(1).atStartOfDay(request.reportingZone()).toInstant();
        Instant monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(request.reportingZone()).toInstant();
        int expectedMeters = request.topologyIndex()
                .smartMeterIdsForTransformerDuring(transformer.id(), monthStart, monthEnd).size();
        return new TransformerMonthlyBalance(transformer.id(), transformer.circuitId(), month,
                null, null, null, null, expectedMeters, 0, null,
                BalanceQualityStatus.INCOMPLETE, Set.of(QualityFlag.COVERAGE_UNKNOWN),
                EnergyClassification.NOT_EVALUABLE);
    }

    static CircuitMonthlyBalance missingCircuitBalance(
            CircuitId circuitId, YearMonth month, R7Request request) {
        int expectedTransformers = request.topologyIndex().transformersForCircuit(circuitId).size();
        return new CircuitMonthlyBalance(circuitId, month,
                null, null, null, null, expectedTransformers, 0, null,
                BalanceQualityStatus.INCOMPLETE, Set.of(QualityFlag.COVERAGE_UNKNOWN),
                EnergyClassification.NOT_EVALUABLE);
    }

    static TransformerMonthlyBalance withClassification(
            TransformerMonthlyBalance balance, EnergyClassification classification) {
        return new TransformerMonthlyBalance(balance.transformerId(), balance.circuitId(), balance.month(),
                balance.macroKwh(), balance.smartKwh(), balance.lossKwh(), balance.lossPct(),
                balance.expectedSmartMeterCount(), balance.observedSmartMeterCount(),
                balance.coverageFraction(), balance.qualityStatus(), balance.qualityFlags(), classification);
    }

    static CircuitMonthlyBalance withClassification(
            CircuitMonthlyBalance balance, EnergyClassification classification) {
        return new CircuitMonthlyBalance(balance.circuitId(), balance.month(),
                balance.macroKwh(), balance.smartKwh(), balance.lossKwh(), balance.lossPct(),
                balance.expectedTransformerCount(), balance.observedTransformerCount(),
                balance.coverageFraction(), balance.qualityStatus(), balance.qualityFlags(), classification);
    }

    record ClassificationDecision(EnergyClassification classification, int consecutiveMonths) { }
}
