package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Entradas de transformadores esperados en un circuito/mes; no consolida energías. */
public record CircuitBalanceInput(CircuitId circuitId, YearMonth month,
                                  List<TransformerId> expectedTransformerIds,
                                  List<TransformerBalanceInput> transformerInputs) {
    public CircuitBalanceInput {
        Objects.requireNonNull(circuitId, "circuitId is required");
        Objects.requireNonNull(month, "month is required");
        expectedTransformerIds = List.copyOf(Objects.requireNonNull(expectedTransformerIds, "expectedTransformerIds is required"));
        transformerInputs = List.copyOf(Objects.requireNonNull(transformerInputs, "transformerInputs is required"));
        HashSet<TransformerId> expectedIds = new HashSet<>(expectedTransformerIds);
        if (expectedIds.size() != expectedTransformerIds.size()) {
            throw new IllegalArgumentException("expected transformer IDs must be unique");
        }
        expectedTransformerIds.forEach(id -> Objects.requireNonNull(id, "expected transformer ID is required"));
        HashSet<TransformerId> observed = new HashSet<>();
        for (TransformerBalanceInput input : transformerInputs) {
            Objects.requireNonNull(input, "transformer input is required");
            if (!input.circuitId().equals(circuitId) || !input.month().equals(month)
                    || !expectedIds.contains(input.transformerId())) {
                throw new IllegalArgumentException("transformer input does not belong to the expected circuit/month population");
            }
            if (!observed.add(input.transformerId())) {
                throw new IllegalArgumentException("duplicate transformer input: " + input.transformerId().value());
            }
        }
    }

    public int expectedTransformerCount() { return expectedTransformerIds.size(); }
    public int observedTransformerCount() { return transformerInputs.size(); }
}
