package edu.icesi.smartgrid.ami.simulador.domain;

import java.util.Objects;

/** Field terminal identity; field reports remain separate from electrical telemetry. */
public record FieldTerminal(EntityId id) {
    public FieldTerminal {
        Objects.requireNonNull(id, "id");
    }
}
