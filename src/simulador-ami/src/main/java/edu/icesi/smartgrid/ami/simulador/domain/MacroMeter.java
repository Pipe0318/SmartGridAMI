package edu.icesi.smartgrid.ami.simulador.domain;

import java.util.Objects;

/** Macro meter associated with the transformer whose input energy it observes. */
public record MacroMeter(EntityId id, EntityId transformerId) {
    public MacroMeter {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(transformerId, "transformerId");
    }
}
