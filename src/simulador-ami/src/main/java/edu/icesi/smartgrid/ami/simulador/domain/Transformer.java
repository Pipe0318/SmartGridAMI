package edu.icesi.smartgrid.ami.simulador.domain;

import java.util.Objects;

/** Transformer associated with exactly one circuit in a topology snapshot. */
public record Transformer(EntityId id, EntityId circuitId) {
    public Transformer {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(circuitId, "circuitId");
    }
}
