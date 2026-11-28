package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Verifica que los fixtures sintéticos se pueden representar; no ejecuta fórmulas R7. */
class SyntheticR7FixtureTest {
    @Test
    void at14NormalTransformerOracleIsRepresentableWithoutCalculatingIt() throws IOException {
        Properties fixture = load("at-14-transformer-balance.properties");
        assertEquals("true", fixture.getProperty("synthetic"));
        assertEquals("1000", fixture.getProperty("macro_kwh"));
        assertEquals("450", fixture.getProperty("smart_1_kwh"));
        assertEquals("350", fixture.getProperty("smart_2_kwh"));

        TransformerMonthlyBalance expected = new TransformerMonthlyBalance(
                new TransformerId(fixture.getProperty("transformer_id")),
                new CircuitId(fixture.getProperty("circuit_id")), YearMonth.parse(fixture.getProperty("month")),
                decimal(fixture, "expected_macro_kwh"), decimal(fixture, "expected_smart_kwh"),
                decimal(fixture, "expected_loss_kwh"), decimal(fixture, "expected_loss_pct"),
                2, 2, BigDecimal.ONE, BalanceQualityStatus.valueOf(fixture.getProperty("expected_quality_status")),
                Set.of(), EnergyClassification.valueOf(fixture.getProperty("expected_classification")));

        assertEquals(new BigDecimal("800"), expected.smartKwh());
        assertEquals(new BigDecimal("200"), expected.lossKwh());
        assertEquals(new BigDecimal("20"), expected.lossPct());
    }

    @Test
    void at15ZeroMissingAndNegativeStatesRemainDistinct() throws IOException {
        Properties fixture = load("at-15-quality-boundaries.properties");
        assertEquals("true", fixture.getProperty("synthetic"));

        TransformerMonthlyBalance zeroMacro = new TransformerMonthlyBalance(new TransformerId("T-ZERO"),
                new CircuitId("C-01"), YearMonth.parse(fixture.getProperty("zero.month")),
                decimal(fixture, "zero.macro_kwh"), decimal(fixture, "zero.smart_kwh"),
                decimal(fixture, "zero.loss_kwh"), null, 1, 1, BigDecimal.ONE,
                BalanceQualityStatus.valueOf(fixture.getProperty("zero.expected_quality_status")),
                Set.of(QualityFlag.ZERO_MACRO_INPUT), EnergyClassification.NOT_EVALUABLE);
        TransformerMonthlyBalance missing = new TransformerMonthlyBalance(new TransformerId("T-MISSING"),
                new CircuitId("C-01"), YearMonth.parse(fixture.getProperty("missing.month")),
                null, null, null, null, 2, 1, new BigDecimal("0.5"),
                BalanceQualityStatus.valueOf(fixture.getProperty("missing.expected_quality_status")),
                Set.of(QualityFlag.MISSING_EXPECTED_SMART_METER), EnergyClassification.NOT_EVALUABLE);
        TransformerMonthlyBalance negative = new TransformerMonthlyBalance(new TransformerId("T-NEGATIVE"),
                new CircuitId("C-01"), YearMonth.parse(fixture.getProperty("negative.month")),
                decimal(fixture, "negative.macro_kwh"), decimal(fixture, "negative.smart_kwh"),
                decimal(fixture, "negative.loss_kwh"), decimal(fixture, "negative.loss_pct"),
                1, 1, BigDecimal.ONE,
                BalanceQualityStatus.valueOf(fixture.getProperty("negative.expected_quality_status")),
                Set.of(QualityFlag.NEGATIVE_RESIDUAL, QualityFlag.REVIEW_REQUIRED), EnergyClassification.NOT_EVALUABLE);

        assertNull(zeroMacro.lossPct());
        assertEquals(0, zeroMacro.lossKwh().compareTo(BigDecimal.ZERO));
        assertNull(missing.lossKwh());
        assertEquals(2, missing.expectedSmartMeterCount());
        assertEquals(1, missing.observedSmartMeterCount());
        assertEquals(new BigDecimal("-20"), negative.lossKwh());
        assertEquals(new BigDecimal("-20"), negative.lossPct());
    }

    @Test
    void at16CircuitAggregationOraclesAndIncompleteStateAreRepresentable() throws IOException {
        Properties fixture = load("at-16-circuit-balance.properties");
        assertEquals("true", fixture.getProperty("synthetic"));

        CircuitMonthlyBalance complete = new CircuitMonthlyBalance(new CircuitId(fixture.getProperty("circuit_id")),
                YearMonth.parse(fixture.getProperty("complete.month")),
                decimal(fixture, "complete.expected_macro_kwh"), decimal(fixture, "complete.expected_smart_kwh"),
                decimal(fixture, "complete.expected_loss_kwh"), decimal(fixture, "complete.expected_loss_pct"),
                2, 2, BigDecimal.ONE, BalanceQualityStatus.VALID, Set.of(), EnergyClassification.NORMAL);
        CircuitMonthlyBalance incomplete = new CircuitMonthlyBalance(new CircuitId(fixture.getProperty("circuit_id")),
                YearMonth.parse(fixture.getProperty("incomplete.month")), null, null, null, null,
                2, 1, new BigDecimal("0.5"), BalanceQualityStatus.INCOMPLETE,
                Set.of(QualityFlag.MISSING_EXPECTED_SMART_METER), EnergyClassification.NOT_EVALUABLE);

        assertEquals(new BigDecimal("4000"), complete.macroKwh());
        assertEquals(new BigDecimal("3650"), complete.smartKwh());
        assertEquals(new BigDecimal("350"), complete.lossKwh());
        assertEquals(new BigDecimal("8.75"), complete.lossPct());
        assertNull(incomplete.lossPct());
        assertEquals(BalanceQualityStatus.INCOMPLETE, incomplete.qualityStatus());
    }

    private static Properties load(String filename) throws IOException {
        try (var stream = SyntheticR7FixtureTest.class.getResourceAsStream("/fixtures/r7/" + filename)) {
            assertNotNull(stream, "missing fixture " + filename);
            Properties properties = new Properties();
            properties.load(stream);
            return properties;
        }
    }

    private static BigDecimal decimal(Properties fixture, String key) {
        return new BigDecimal(fixture.getProperty(key));
    }
}
