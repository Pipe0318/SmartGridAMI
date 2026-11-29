package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Compares already-computed R7 exports without changing or recalculating either result. */
public final class R7ResultReconciler {
    private R7ResultReconciler() { }

    public static ReconciliationReport compare(R7Result expected, R7Result actual, BigDecimal tolerance) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(actual, "actual");
        Objects.requireNonNull(tolerance, "tolerance");
        if (tolerance.signum() < 0) throw new IllegalArgumentException("tolerance must not be negative");

        List<String> differences = new ArrayList<>();
        if (!expected.dataVersion().equals(actual.dataVersion())) differences.add("dataVersion differs");
        if (!expected.topologyVersion().equals(actual.topologyVersion())) differences.add("topologyVersion differs");
        if (!expected.normalizationPolicyVersion().equals(actual.normalizationPolicyVersion())) differences.add("normalizationPolicyVersion differs");
        if (!expected.policyVersion().equals(actual.policyVersion())) differences.add("policyVersion differs");
        if (!expected.reportingZone().equals(actual.reportingZone())) differences.add("reportingZone differs");
        if (!expected.firstMonth().equals(actual.firstMonth()) || !expected.lastMonth().equals(actual.lastMonth())) {
            differences.add("requested month range differs");
        }

        int compared = 0;
        compared += compareTransformer(expected.transformerBalances(), actual.transformerBalances(), tolerance, differences);
        compared += compareCircuit(expected.circuitBalances(), actual.circuitBalances(), tolerance, differences);
        return new ReconciliationReport(compared, differences);
    }

    private static int compareTransformer(List<TransformerMonthlyBalance> expected,
            List<TransformerMonthlyBalance> actual, BigDecimal tolerance, List<String> differences) {
        Map<Key, TransformerMonthlyBalance> left = new HashMap<>();
        Map<Key, TransformerMonthlyBalance> right = new HashMap<>();
        expected.forEach(row -> left.put(new Key(row.transformerId().value(), row.month()), row));
        actual.forEach(row -> right.put(new Key(row.transformerId().value(), row.month()), row));
        TreeSet<Key> keys = new TreeSet<>(); keys.addAll(left.keySet()); keys.addAll(right.keySet());
        int compared = 0;
        for (Key key : keys) {
            TransformerMonthlyBalance a = left.get(key), b = right.get(key);
            if (a == null) { differences.add("unexpected transformer result " + key); continue; }
            if (b == null) { differences.add("missing transformer result " + key); continue; }
            compared++;
            String label = "transformer " + key;
            compareDecimal(label, "macroKwh", a.macroKwh(), b.macroKwh(), tolerance, differences);
            compareDecimal(label, "smartKwh", a.smartKwh(), b.smartKwh(), tolerance, differences);
            compareDecimal(label, "lossKwh", a.lossKwh(), b.lossKwh(), tolerance, differences);
            compareDecimal(label, "lossPct", a.lossPct(), b.lossPct(), tolerance, differences);
            compareDecimal(label, "coverageFraction", a.coverageFraction(), b.coverageFraction(), tolerance, differences);
            if (!a.circuitId().equals(b.circuitId())) differences.add(label + " circuitId differs");
            if (a.expectedSmartMeterCount() != b.expectedSmartMeterCount()
                    || a.observedSmartMeterCount() != b.observedSmartMeterCount()) differences.add(label + " meter counts differ");
            if (a.qualityStatus() != b.qualityStatus()) differences.add(label + " qualityStatus differs");
            if (!a.qualityFlags().equals(b.qualityFlags())) differences.add(label + " qualityFlags differ");
            if (a.classification() != b.classification()) differences.add(label + " classification differs");
        }
        return compared;
    }

    private static int compareCircuit(List<CircuitMonthlyBalance> expected,
            List<CircuitMonthlyBalance> actual, BigDecimal tolerance, List<String> differences) {
        Map<Key, CircuitMonthlyBalance> left = new HashMap<>();
        Map<Key, CircuitMonthlyBalance> right = new HashMap<>();
        expected.forEach(row -> left.put(new Key(row.circuitId().value(), row.month()), row));
        actual.forEach(row -> right.put(new Key(row.circuitId().value(), row.month()), row));
        TreeSet<Key> keys = new TreeSet<>(); keys.addAll(left.keySet()); keys.addAll(right.keySet());
        int compared = 0;
        for (Key key : keys) {
            CircuitMonthlyBalance a = left.get(key), b = right.get(key);
            if (a == null) { differences.add("unexpected circuit result " + key); continue; }
            if (b == null) { differences.add("missing circuit result " + key); continue; }
            compared++;
            String label = "circuit " + key;
            compareDecimal(label, "macroKwh", a.macroKwh(), b.macroKwh(), tolerance, differences);
            compareDecimal(label, "smartKwh", a.smartKwh(), b.smartKwh(), tolerance, differences);
            compareDecimal(label, "lossKwh", a.lossKwh(), b.lossKwh(), tolerance, differences);
            compareDecimal(label, "lossPct", a.lossPct(), b.lossPct(), tolerance, differences);
            compareDecimal(label, "coverageFraction", a.coverageFraction(), b.coverageFraction(), tolerance, differences);
            if (a.expectedTransformerCount() != b.expectedTransformerCount()
                    || a.observedTransformerCount() != b.observedTransformerCount()) differences.add(label + " transformer counts differ");
            if (a.qualityStatus() != b.qualityStatus()) differences.add(label + " qualityStatus differs");
            if (!a.qualityFlags().equals(b.qualityFlags())) differences.add(label + " qualityFlags differ");
            if (a.classification() != b.classification()) differences.add(label + " classification differs");
        }
        return compared;
    }

    private static void compareDecimal(String label, String field, BigDecimal expected, BigDecimal actual,
            BigDecimal tolerance, List<String> differences) {
        if (expected == null || actual == null) {
            if (expected != actual) differences.add(label + " " + field + " nullability differs");
        } else if (expected.subtract(actual).abs().compareTo(tolerance) > 0) {
            differences.add(label + " " + field + " differs: expected=" + expected + ", actual=" + actual);
        }
    }

    public record ReconciliationReport(int comparedEntries, List<String> differences) {
        public ReconciliationReport {
            if (comparedEntries < 0) throw new IllegalArgumentException("comparedEntries must not be negative");
            differences = List.copyOf(Objects.requireNonNull(differences, "differences"));
        }
        public boolean equivalent() { return differences.isEmpty(); }
    }

    private record Key(String entityId, YearMonth month) implements Comparable<Key> {
        private Key { Objects.requireNonNull(entityId); Objects.requireNonNull(month); }
        @Override public int compareTo(Key other) {
            int byId = entityId.compareTo(other.entityId);
            return byId != 0 ? byId : month.compareTo(other.month);
        }
        @Override public String toString() { return entityId + "/" + month; }
    }
}
