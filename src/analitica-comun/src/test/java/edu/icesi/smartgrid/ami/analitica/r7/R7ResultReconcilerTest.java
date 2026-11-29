package edu.icesi.smartgrid.ami.analitica.r7;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R7ResultReconcilerTest {
    @Test
    void equivalentExportsMatchWithinDeclaredTolerance() {
        var report = R7ResultReconciler.compare(result(true, "200.000"), result(true, "200"), BigDecimal.ZERO);
        assertTrue(report.equivalent());
        assertTrue(report.comparedEntries() == 2);
    }

    @Test
    void missingPartitionsAndChangedValuesAreReportedWithoutChangingResults() {
        var report = R7ResultReconciler.compare(result(true, "200"), result(false, "201"), new BigDecimal("0.1"));
        assertFalse(report.equivalent());
        assertTrue(report.differences().stream().anyMatch(text -> text.contains("missing transformer result")));
        assertTrue(report.differences().stream().anyMatch(text -> text.contains("lossKwh differs")));
    }

    private static R7Result result(boolean includeTransformer, String loss) {
        YearMonth month = YearMonth.of(2025, 1);
        BigDecimal lossValue = new BigDecimal(loss);
        BigDecimal smart = new BigDecimal("1000").subtract(lossValue);
        TransformerMonthlyBalance transformer = new TransformerMonthlyBalance(new TransformerId("T-1"),
                new CircuitId("C-1"), month, new BigDecimal("1000"), smart,
                lossValue, lossValue.movePointLeft(1), 2, 2, BigDecimal.ONE,
                BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL);
        CircuitMonthlyBalance circuit = new CircuitMonthlyBalance(new CircuitId("C-1"), month,
                new BigDecimal("1000"), smart, lossValue,
                lossValue.movePointLeft(1), 1, 1, BigDecimal.ONE,
                BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL);
        return new R7Result(new DataVersion("dataset-v1"), new TopologyVersion("topology-v1"),
                new NormalizationPolicyVersion("normalization-v1"), new R7PolicyVersion("policy-v1"),
                ZoneId.of("UTC"), month, month, includeTransformer ? List.of(transformer) : List.of(), List.of(circuit));
    }
}
