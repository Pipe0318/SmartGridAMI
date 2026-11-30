package edu.icesi.smartgrid.ami.analitica.dataset;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/** Compares mapped monthly reference rows with calculated values after the caller validates scope and units. */
public final class ReferenceBalanceComparator {
    private ReferenceBalanceComparator() { }

    public static Report compare(List<Row> reference, List<Row> calculated, BigDecimal tolerance) {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(calculated, "calculated");
        Objects.requireNonNull(tolerance, "tolerance");
        if (tolerance.signum() < 0) throw new IllegalArgumentException("tolerance must not be negative");
        Map<Key, Row> left = index(reference, "reference");
        Map<Key, Row> right = index(calculated, "calculated");
        TreeSet<Key> keys = new TreeSet<>(); keys.addAll(left.keySet()); keys.addAll(right.keySet());
        List<Difference> differences = new ArrayList<>();
        int compared = 0;
        for (Key key : keys) {
            Row expected = left.get(key), actual = right.get(key);
            if (expected == null) differences.add(new Difference(key, null, actual.value(), "unexpected calculated key"));
            else if (actual == null) differences.add(new Difference(key, expected.value(), null, "missing calculated key"));
            else {
                compared++;
                if (!expected.unit().equals(actual.unit())) {
                    differences.add(new Difference(key, expected.value(), actual.value(), "unit differs"));
                } else if (expected.value().subtract(actual.value()).abs().compareTo(tolerance) > 0) {
                    differences.add(new Difference(key, expected.value(), actual.value(), "outside tolerance"));
                }
            }
        }
        return new Report(reference.size(), calculated.size(), compared, differences);
    }

    private static Map<Key, Row> index(List<Row> rows, String label) {
        Map<Key, Row> result = new HashMap<>();
        for (Row row : rows) {
            Objects.requireNonNull(row, label + " row");
            if (result.putIfAbsent(row.key(), row) != null) {
                throw new IllegalArgumentException("duplicate " + label + " monthly balance key: " + row.key());
            }
        }
        return result;
    }

    public record Row(String entityKind, String entityId, YearMonth month, String unit, BigDecimal value) {
        public Row {
            entityKind = requireText(entityKind, "entityKind");
            entityId = requireText(entityId, "entityId");
            Objects.requireNonNull(month, "month");
            unit = requireText(unit, "unit");
            Objects.requireNonNull(value, "value");
        }
        private Key key() { return new Key(entityKind, entityId, month); }
    }

    public record Difference(Key key, BigDecimal referenceValue, BigDecimal calculatedValue, String reason) {
        public Difference { Objects.requireNonNull(key); Objects.requireNonNull(reason); }
    }

    public record Report(int referenceRows, int calculatedRows, int comparedRows, List<Difference> differences) {
        public Report {
            if (referenceRows < 0 || calculatedRows < 0 || comparedRows < 0) throw new IllegalArgumentException("row counts must not be negative");
            differences = List.copyOf(Objects.requireNonNull(differences));
        }
        public boolean completeMatch() {
            return differences.isEmpty() && referenceRows == calculatedRows && comparedRows == referenceRows;
        }
    }

    public record Key(String entityKind, String entityId, YearMonth month) implements Comparable<Key> {
        public Key { Objects.requireNonNull(entityKind); Objects.requireNonNull(entityId); Objects.requireNonNull(month); }
        @Override public int compareTo(Key other) {
            int type = entityKind.compareTo(other.entityKind);
            if (type != 0) return type;
            int id = entityId.compareTo(other.entityId);
            return id != 0 ? id : month.compareTo(other.month);
        }
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return value;
    }
}
