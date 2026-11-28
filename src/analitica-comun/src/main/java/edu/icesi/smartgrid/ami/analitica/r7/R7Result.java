package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Resultado versionado y ordenado; esta clase no ejecuta el cálculo R7. */
public record R7Result(DataVersion dataVersion, TopologyVersion topologyVersion,
                       NormalizationPolicyVersion normalizationPolicyVersion,
                       R7PolicyVersion policyVersion, ZoneId reportingZone,
                       YearMonth firstMonth, YearMonth lastMonth,
                       List<TransformerMonthlyBalance> transformerBalances,
                       List<CircuitMonthlyBalance> circuitBalances) {
    public R7Result {
        Objects.requireNonNull(dataVersion, "dataVersion is required");
        Objects.requireNonNull(topologyVersion, "topologyVersion is required");
        Objects.requireNonNull(normalizationPolicyVersion, "normalizationPolicyVersion is required");
        Objects.requireNonNull(policyVersion, "policyVersion is required");
        Objects.requireNonNull(reportingZone, "reportingZone is required");
        Objects.requireNonNull(firstMonth, "firstMonth is required");
        Objects.requireNonNull(lastMonth, "lastMonth is required");
        if (firstMonth.isAfter(lastMonth)) {
            throw new IllegalArgumentException("firstMonth must be on or before lastMonth");
        }
        transformerBalances = Objects.requireNonNull(transformerBalances, "transformerBalances is required").stream()
                .map(balance -> Objects.requireNonNull(balance, "transformer balance is required"))
                .sorted(Comparator.comparing((TransformerMonthlyBalance b) -> b.transformerId().value())
                        .thenComparing(TransformerMonthlyBalance::month))
                .toList();
        circuitBalances = Objects.requireNonNull(circuitBalances, "circuitBalances is required").stream()
                .map(balance -> Objects.requireNonNull(balance, "circuit balance is required"))
                .sorted(Comparator.comparing((CircuitMonthlyBalance b) -> b.circuitId().value())
                        .thenComparing(CircuitMonthlyBalance::month))
                .toList();
        HashSet<TransformerMonthKey> transformerKeys = new HashSet<>();
        for (TransformerMonthlyBalance balance : transformerBalances) {
            checkMonth(balance.month(), firstMonth, lastMonth);
            if (!transformerKeys.add(new TransformerMonthKey(balance.transformerId(), balance.month()))) {
                throw new IllegalArgumentException("duplicate transformer/month result");
            }
        }
        HashSet<CircuitMonthKey> circuitKeys = new HashSet<>();
        for (CircuitMonthlyBalance balance : circuitBalances) {
            checkMonth(balance.month(), firstMonth, lastMonth);
            if (!circuitKeys.add(new CircuitMonthKey(balance.circuitId(), balance.month()))) {
                throw new IllegalArgumentException("duplicate circuit/month result");
            }
        }
    }

    private static void checkMonth(YearMonth month, YearMonth firstMonth, YearMonth lastMonth) {
        if (month.isBefore(firstMonth) || month.isAfter(lastMonth)) {
            throw new IllegalArgumentException("result month is outside the requested range");
        }
    }

    private record TransformerMonthKey(TransformerId transformerId, YearMonth month) { }
    private record CircuitMonthKey(CircuitId circuitId, YearMonth month) { }
}
