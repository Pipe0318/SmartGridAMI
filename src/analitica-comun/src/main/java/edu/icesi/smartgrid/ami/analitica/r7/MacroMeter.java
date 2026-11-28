package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

/** Macromedidor eléctrico; su asociación temporal con un transformador vive en TopologyAssociation. */
public record MacroMeter(MeterId id) {
    public MacroMeter { Objects.requireNonNull(id, "id is required"); }
}
