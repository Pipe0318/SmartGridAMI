package edu.icesi.smartgrid.ami.analitica.dataset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReferenceBalanceComparatorTest {
    @Test
    void comparesExplicitlyMappedReferenceValuesAndCoverage() {
        var row = new ReferenceBalanceComparator.Row("TRANSFORMER", "T-1", YearMonth.of(2025, 1),
                "kWh", new BigDecimal("200.00"));
        var matches = ReferenceBalanceComparator.compare(List.of(row), List.of(
                new ReferenceBalanceComparator.Row("TRANSFORMER", "T-1", YearMonth.of(2025, 1),
                        "kWh", new BigDecimal("200.01"))), new BigDecimal("0.01"));
        assertTrue(matches.completeMatch());

        var missing = ReferenceBalanceComparator.compare(List.of(row), List.of(), BigDecimal.ZERO);
        assertFalse(missing.completeMatch());
        assertTrue(missing.differences().getFirst().reason().equals("missing calculated key"));
    }

    @Test
    void duplicateKeysMustBeResolvedBeforeReconciliation() {
        var row = new ReferenceBalanceComparator.Row("CIRCUIT", "C-1", YearMonth.of(2025, 1),
                "kWh", BigDecimal.TEN);
        assertThrows(IllegalArgumentException.class,
                () -> ReferenceBalanceComparator.compare(List.of(row, row), List.of(row), BigDecimal.ZERO));
    }
}
