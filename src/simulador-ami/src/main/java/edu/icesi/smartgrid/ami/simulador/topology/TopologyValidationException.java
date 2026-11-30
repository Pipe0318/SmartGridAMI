package edu.icesi.smartgrid.ami.simulador.topology;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import java.util.Objects;

/** Explicit rejection of a duplicate or unresolved topology identity/reference. */
public final class TopologyValidationException extends IllegalArgumentException {
    private final Reason reason;
    private final EntityId entityId;

    TopologyValidationException(Reason reason, EntityId entityId, String message) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason");
        this.entityId = Objects.requireNonNull(entityId, "entityId");
    }

    public Reason reason() {
        return reason;
    }

    public EntityId entityId() {
        return entityId;
    }

    public enum Reason {
        DUPLICATE_ID,
        UNKNOWN_CIRCUIT,
        UNKNOWN_TRANSFORMER,
        UNKNOWN_SMART_METER,
        UNKNOWN_MACRO_METER,
        UNKNOWN_FIELD_TERMINAL,
        TRANSFORMER_MISMATCH
    }
}
