package edu.icesi.smartgrid.ami.simulador.domain;

import java.util.Objects;

/** Smart Meter associated with one transformer. */
public record SmartMeter(EntityId id, EntityId transformerId) {
    public SmartMeter {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(transformerId, "transformerId");
    }
}
