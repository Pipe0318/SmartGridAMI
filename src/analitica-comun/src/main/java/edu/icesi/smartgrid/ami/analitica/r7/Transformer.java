package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

public record Transformer(TransformerId id, CircuitId circuitId) {
    public Transformer {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(circuitId, "circuitId is required");
    }
}
