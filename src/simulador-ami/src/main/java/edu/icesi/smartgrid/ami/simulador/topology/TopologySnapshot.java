package edu.icesi.smartgrid.ami.simulador.topology;

import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Immutable topology inventory with per-kind ID indexes and validated parent references.
 * Identifiers are unique within each entity kind; their cross-kind namespaces remain distinct.
 */
public final class TopologySnapshot {
    private final NavigableMap<EntityId, Circuit> circuitsById;
    private final NavigableMap<EntityId, Transformer> transformersById;
    private final NavigableMap<EntityId, SmartMeter> smartMetersById;
    private final NavigableMap<EntityId, MacroMeter> macroMetersById;
    private final NavigableMap<EntityId, FieldTerminal> fieldTerminalsById;

    public TopologySnapshot(
            Collection<Circuit> circuits,
            Collection<Transformer> transformers,
            Collection<SmartMeter> smartMeters,
            Collection<MacroMeter> macroMeters,
            Collection<FieldTerminal> fieldTerminals) {
        circuitsById = index(circuits, Circuit::id, "circuit");
        transformersById = index(transformers, Transformer::id, "transformer");
        smartMetersById = index(smartMeters, SmartMeter::id, "smart meter");
        macroMetersById = index(macroMeters, MacroMeter::id, "macro meter");
        fieldTerminalsById = index(fieldTerminals, FieldTerminal::id, "field terminal");
        validateReferences();
    }

    public List<Circuit> circuits() {
        return List.copyOf(circuitsById.values());
    }

    public List<Transformer> transformers() {
        return List.copyOf(transformersById.values());
    }

    public List<SmartMeter> smartMeters() {
        return List.copyOf(smartMetersById.values());
    }

    public List<MacroMeter> macroMeters() {
        return List.copyOf(macroMetersById.values());
    }

    public List<FieldTerminal> fieldTerminals() {
        return List.copyOf(fieldTerminalsById.values());
    }

    public NavigableMap<EntityId, Circuit> circuitsById() {
        return circuitsById;
    }

    public NavigableMap<EntityId, Transformer> transformersById() {
        return transformersById;
    }

    public NavigableMap<EntityId, SmartMeter> smartMetersById() {
        return smartMetersById;
    }

    public NavigableMap<EntityId, MacroMeter> macroMetersById() {
        return macroMetersById;
    }

    public NavigableMap<EntityId, FieldTerminal> fieldTerminalsById() {
        return fieldTerminalsById;
    }

    public Optional<Circuit> circuit(EntityId id) {
        return Optional.ofNullable(circuitsById.get(Objects.requireNonNull(id, "id")));
    }

    public Optional<Transformer> transformer(EntityId id) {
        return Optional.ofNullable(transformersById.get(Objects.requireNonNull(id, "id")));
    }

    public Optional<SmartMeter> smartMeter(EntityId id) {
        return Optional.ofNullable(smartMetersById.get(Objects.requireNonNull(id, "id")));
    }

    public Optional<MacroMeter> macroMeter(EntityId id) {
        return Optional.ofNullable(macroMetersById.get(Objects.requireNonNull(id, "id")));
    }

    public Optional<FieldTerminal> fieldTerminal(EntityId id) {
        return Optional.ofNullable(fieldTerminalsById.get(Objects.requireNonNull(id, "id")));
    }

    public Circuit requireCircuit(EntityId id) {
        return require(circuitsById, id, TopologyValidationException.Reason.UNKNOWN_CIRCUIT,
                "Unknown circuit");
    }

    public Transformer requireTransformer(EntityId id) {
        return require(transformersById, id, TopologyValidationException.Reason.UNKNOWN_TRANSFORMER,
                "Unknown transformer");
    }

    public SmartMeter requireSmartMeter(EntityId id) {
        return require(smartMetersById, id, TopologyValidationException.Reason.UNKNOWN_SMART_METER,
                "Unknown smart meter");
    }

    public MacroMeter requireMacroMeter(EntityId id) {
        return require(macroMetersById, id, TopologyValidationException.Reason.UNKNOWN_MACRO_METER,
                "Unknown macro meter");
    }

    public FieldTerminal requireFieldTerminal(EntityId id) {
        return require(fieldTerminalsById, id, TopologyValidationException.Reason.UNKNOWN_FIELD_TERMINAL,
                "Unknown field terminal");
    }

    /** Resolves both R12 IDs and confirms that the meter belongs to the stated transformer. */
    public SmartMeter validateSmartMeterAssociation(EntityId meterId, EntityId transformerId) {
        SmartMeter meter = requireSmartMeter(meterId);
        requireTransformer(transformerId);
        if (!meter.transformerId().equals(transformerId)) {
            throw failure(TopologyValidationException.Reason.TRANSFORMER_MISMATCH, meterId,
                    "Smart meter is associated with a different transformer");
        }
        return meter;
    }

    /** Resolves both R12 IDs and confirms that the macro meter observes the stated transformer. */
    public MacroMeter validateMacroMeterAssociation(EntityId meterId, EntityId transformerId) {
        MacroMeter meter = requireMacroMeter(meterId);
        requireTransformer(transformerId);
        if (!meter.transformerId().equals(transformerId)) {
            throw failure(TopologyValidationException.Reason.TRANSFORMER_MISMATCH, meterId,
                    "Macro meter is associated with a different transformer");
        }
        return meter;
    }

    private void validateReferences() {
        for (Transformer transformer : transformersById.values()) {
            require(circuitsById, transformer.circuitId(), TopologyValidationException.Reason.UNKNOWN_CIRCUIT,
                    "Transformer references an unknown circuit");
        }
        for (SmartMeter meter : smartMetersById.values()) {
            require(transformersById, meter.transformerId(), TopologyValidationException.Reason.UNKNOWN_TRANSFORMER,
                    "Smart meter references an unknown transformer");
        }
        for (MacroMeter meter : macroMetersById.values()) {
            require(transformersById, meter.transformerId(), TopologyValidationException.Reason.UNKNOWN_TRANSFORMER,
                    "Macro meter references an unknown transformer");
        }
    }

    private static <T> NavigableMap<EntityId, T> index(
            Collection<T> entities, IdExtractor<T> idExtractor, String kind) {
        Objects.requireNonNull(entities, kind + "s");
        TreeMap<EntityId, T> index = new TreeMap<>();
        for (T entity : entities) {
            Objects.requireNonNull(entity, kind);
            EntityId id = Objects.requireNonNull(idExtractor.id(entity), kind + " ID");
            if (index.putIfAbsent(id, entity) != null) {
                throw failure(TopologyValidationException.Reason.DUPLICATE_ID, id,
                        "Duplicate " + kind + " ID: " + id);
            }
        }
        return Collections.unmodifiableNavigableMap(index);
    }

    private static <T> T require(
            NavigableMap<EntityId, T> index,
            EntityId id,
            TopologyValidationException.Reason reason,
            String message) {
        Objects.requireNonNull(id, "id");
        T entity = index.get(id);
        if (entity == null) {
            throw failure(reason, id, message + ": " + id);
        }
        return entity;
    }

    private static TopologyValidationException failure(
            TopologyValidationException.Reason reason, EntityId id, String message) {
        return new TopologyValidationException(reason, id, message);
    }

    @FunctionalInterface
    private interface IdExtractor<T> {
        EntityId id(T entity);
    }
}
