package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

public record Circuit(CircuitId id) {
    public Circuit { Objects.requireNonNull(id, "id is required"); }
}
