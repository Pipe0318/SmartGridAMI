package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BalanceInputMembershipTest {
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("norm-v1");
    private static final TransformerId TRANSFORMER = new TransformerId("T-1");
    private static final CircuitId CIRCUIT = new CircuitId("C-1");
    private static final YearMonth MONTH = YearMonth.of(2025, 1);

    @Test
    void transformerPopulationChecksRemainCorrectForLargeExpectedAndObservedSets() {
        List<MeterId> expected = new ArrayList<>();
        List<MonthlyEnergy> observed = new ArrayList<>();
        for (int index = 0; index < 5000; index++) {
            MeterId meter = new MeterId("SM-" + index);
            expected.add(meter);
            observed.add(energy(meter, "A-" + index));
        }
        TransformerBalanceInput input = new TransformerBalanceInput(TRANSFORMER, CIRCUIT,
                MONTH, expected, Optional.empty(), observed);
        assertEquals(5000, input.expectedSmartMeterCount());
        assertEquals(5000, input.observedSmartMeterCount());
        assertEquals(expected, input.expectedSmartMeterIds());
        assertEquals(observed, input.smartEnergies());

        assertThrows(IllegalArgumentException.class, () -> new TransformerBalanceInput(
                TRANSFORMER, CIRCUIT, MONTH, List.of(expected.getFirst(), expected.getFirst()),
                Optional.empty(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new TransformerBalanceInput(
                TRANSFORMER, CIRCUIT, MONTH, expected, Optional.empty(),
                List.of(energy(new MeterId("SM-unexpected"), "unexpected"))));
        assertThrows(IllegalArgumentException.class, () -> new TransformerBalanceInput(
                TRANSFORMER, CIRCUIT, MONTH, expected, Optional.empty(),
                List.of(observed.getFirst(), observed.getFirst())));
        assertThrows(UnsupportedOperationException.class, () -> input.expectedSmartMeterIds().add(new MeterId("SM-x")));
    }

    @Test
    void circuitPopulationChecksRejectUnexpectedAndDuplicateTransformersAndKeepInputOrder() {
        List<TransformerId> expected = new ArrayList<>();
        List<TransformerBalanceInput> observed = new ArrayList<>();
        for (int index = 0; index < 2500; index++) {
            TransformerId id = new TransformerId("T-" + index);
            expected.add(id);
            observed.add(new TransformerBalanceInput(id, CIRCUIT, MONTH,
                    List.of(), Optional.empty(), List.of()));
        }
        CircuitBalanceInput input = new CircuitBalanceInput(CIRCUIT, MONTH, expected, observed);
        assertEquals(expected, input.expectedTransformerIds());
        assertEquals(observed, input.transformerInputs());
        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(CIRCUIT, MONTH,
                List.of(expected.getFirst(), expected.getFirst()), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(CIRCUIT, MONTH,
                expected, List.of(new TransformerBalanceInput(new TransformerId("T-unexpected"), CIRCUIT,
                        MONTH, List.of(), Optional.empty(), List.of()))));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBalanceInput(CIRCUIT, MONTH,
                expected, List.of(observed.getFirst(), observed.getFirst())));
        assertThrows(UnsupportedOperationException.class,
                () -> input.transformerInputs().add(observed.getFirst()));
    }

    private static MonthlyEnergy energy(MeterId meter, String association) {
        return new MonthlyEnergy(meter, MeterKind.SMART_METER, NORMALIZATION,
                new AssociationId(association), TRANSFORMER, MONTH,
                BigDecimal.ONE, BigDecimal.ONE, EnergyQualityStatus.VALID, Set.of());
    }
}
