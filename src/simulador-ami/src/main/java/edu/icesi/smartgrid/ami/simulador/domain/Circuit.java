package edu.icesi.smartgrid.ami.simulador.domain;

import java.util.Objects;

/** Circuit node in the synthetic simulator topology. */
public record Circuit(EntityId id) {
    public Circuit {
        Objects.requireNonNull(id, "id");
    }
}
