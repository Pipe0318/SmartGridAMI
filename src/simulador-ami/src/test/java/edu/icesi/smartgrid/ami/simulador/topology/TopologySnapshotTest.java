package edu.icesi.smartgrid.ami.simulador.topology;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.transport.TransportEnvelope;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TopologySnapshotTest {
    private static EntityId id(String value) {
        return new EntityId(value);
    }

    @Test
    void indexesAllDeviceKindsAndReturnsCanonicalOrder() {
        TopologySnapshot topology = topology(
                List.of(new Circuit(id("C-2")), new Circuit(id("C-1"))),
                List.of(new Transformer(id("T-2"), id("C-2")),
                        new Transformer(id("T-1"), id("C-1"))),
                List.of(new SmartMeter(id("SM-2"), id("T-2")),
                        new SmartMeter(id("SM-1"), id("T-1"))),
                List.of(new MacroMeter(id("MM-2"), id("T-2")),
                        new MacroMeter(id("MM-1"), id("T-1"))),
                List.of(new FieldTerminal(id("FT-2")), new FieldTerminal(id("FT-1"))));

        assertEquals(List.of("C-1", "C-2"), topology.circuits().stream().map(Circuit::id).map(Object::toString).toList());
        assertEquals(List.of("T-1", "T-2"), topology.transformers().stream()
                .map(Transformer::id).map(Object::toString).toList());
        assertEquals("T-2", topology.validateSmartMeterAssociation(id("SM-2"), id("T-2"))
                .transformerId().toString());
        assertEquals("T-1", topology.validateMacroMeterAssociation(id("MM-1"), id("T-1"))
                .transformerId().toString());
        assertEquals(List.of("FT-1", "FT-2"), topology.fieldTerminals().stream()
                .map(FieldTerminal::id).map(Object::toString).toList());
    }

    @Test
    void rejectsDuplicateIdsWithinEachEntityType() {
        assertReason(TopologyValidationException.Reason.DUPLICATE_ID, () -> topology(
                List.of(new Circuit(id("C-1")), new Circuit(id("C-1"))), List.of(), List.of(), List.of(), List.of()));
        assertReason(TopologyValidationException.Reason.DUPLICATE_ID, () -> topology(
                List.of(new Circuit(id("C-1"))),
                List.of(new Transformer(id("T-1"), id("C-1")), new Transformer(id("T-1"), id("C-1"))),
                List.of(), List.of(), List.of()));
        assertReason(TopologyValidationException.Reason.DUPLICATE_ID, () -> topology(
                List.of(new Circuit(id("C-1"))), List.of(new Transformer(id("T-1"), id("C-1"))),
                List.of(new SmartMeter(id("SM-1"), id("T-1")), new SmartMeter(id("SM-1"), id("T-1"))),
                List.of(), List.of()));
        assertReason(TopologyValidationException.Reason.DUPLICATE_ID, () -> topology(
                List.of(new Circuit(id("C-1"))), List.of(new Transformer(id("T-1"), id("C-1"))), List.of(),
                List.of(new MacroMeter(id("MM-1"), id("T-1")), new MacroMeter(id("MM-1"), id("T-1"))),
                List.of()));
        assertReason(TopologyValidationException.Reason.DUPLICATE_ID, () -> topology(
                List.of(), List.of(), List.of(), List.of(),
                List.of(new FieldTerminal(id("FT-1")), new FieldTerminal(id("FT-1")))));
    }

    @Test
    void rejectsMissingParentAssociations() {
        assertReason(TopologyValidationException.Reason.UNKNOWN_CIRCUIT, () -> topology(
                List.of(), List.of(new Transformer(id("T-1"), id("C-missing"))), List.of(), List.of(), List.of()));
        assertReason(TopologyValidationException.Reason.UNKNOWN_TRANSFORMER, () -> topology(
                List.of(new Circuit(id("C-1"))), List.of(),
                List.of(new SmartMeter(id("SM-1"), id("T-missing"))), List.of(), List.of()));
        assertReason(TopologyValidationException.Reason.UNKNOWN_TRANSFORMER, () -> topology(
                List.of(new Circuit(id("C-1"))), List.of(), List.of(),
                List.of(new MacroMeter(id("MM-1"), id("T-missing"))), List.of()));
    }

    @Test
    void rejectsOrphanAndMismatchedR12EntityReferences() {
        TopologySnapshot topology = topology(
                List.of(new Circuit(id("C-1")), new Circuit(id("C-2"))),
                List.of(new Transformer(id("T-1"), id("C-1")), new Transformer(id("T-2"), id("C-2"))),
                List.of(new SmartMeter(id("SM-1"), id("T-1"))),
                List.of(new MacroMeter(id("MM-1"), id("T-1"))), List.of());

        assertReason(TopologyValidationException.Reason.UNKNOWN_SMART_METER,
                () -> topology.validateSmartMeterAssociation(id("SM-missing"), id("T-1")));
        assertReason(TopologyValidationException.Reason.UNKNOWN_MACRO_METER,
                () -> topology.validateMacroMeterAssociation(id("MM-missing"), id("T-1")));
        assertReason(TopologyValidationException.Reason.TRANSFORMER_MISMATCH,
                () -> topology.validateSmartMeterAssociation(id("SM-1"), id("T-2")));
        assertReason(TopologyValidationException.Reason.TRANSFORMER_MISMATCH,
                () -> topology.validateMacroMeterAssociation(id("MM-1"), id("T-2")));
        assertReason(TopologyValidationException.Reason.UNKNOWN_TRANSFORMER,
                () -> topology.validateSmartMeterAssociation(id("SM-1"), id("T-missing")));
        assertReason(TopologyValidationException.Reason.UNKNOWN_FIELD_TERMINAL,
                () -> topology.requireFieldTerminal(id("FT-missing")));
    }

    @Test
    void exposesImmutableIndexesAndAllowsTypedNamespacesToShareAnId() {
        TopologySnapshot topology = topology(
                List.of(new Circuit(id("shared"))),
                List.of(new Transformer(id("shared"), id("shared"))), List.of(), List.of(), List.of());

        assertThrows(UnsupportedOperationException.class, () -> topology.circuits().clear());
        assertThrows(UnsupportedOperationException.class, () -> topology.circuitsById().clear());
        assertTrue(topology.circuit(id("shared")).isPresent());
        assertTrue(topology.transformer(id("shared")).isPresent());

        List<Circuit> mutableInput = new ArrayList<>(List.of(new Circuit(id("C-copy"))));
        TopologySnapshot defensiveCopy = topology(
                mutableInput, List.of(), List.of(), List.of(), List.of());
        mutableInput.clear();
        assertEquals(List.of("C-copy"), defensiveCopy.circuits().stream()
                .map(Circuit::id).map(Object::toString).toList());
    }

    @Test
    void validatesIdentifiersWithoutChangingTheirRepresentation() {
        EntityId id = new EntityId("Meter-A");
        assertEquals("Meter-A", id.value());
        assertThrows(IllegalArgumentException.class, () -> new EntityId(" \t"));
        assertThrows(IllegalArgumentException.class, () -> new EntityId("meter\u0001id"));
        assertThrows(IllegalArgumentException.class, () -> new EntityId("x".repeat(129)));
        assertEquals("M".repeat(128), new EntityId("M".repeat(128)).value());
    }

    @Test
    void malformedUtf16IdentifiersCannotCollideAfterUtf8CorrelationEncoding() {
        String isolatedHigh = String.valueOf((char) 0xD800);
        assertThrows(IllegalArgumentException.class, () -> new EntityId(isolatedHigh));
        assertThrows(IllegalArgumentException.class, () -> new EntityId(String.valueOf((char) 0xDC00)));

        String supplementary = "meter-\uD83D\uDE00";
        String combining = "e\u0301";
        assertEquals(supplementary, new EntityId(supplementary).value());
        assertEquals(combining, new EntityId(combining).value());
        assertNotEquals(combining, new EntityId("é").value(), "valid identifiers remain literal and are not normalized");
        assertNotEquals(messageId(new EntityId("?")), messageId(new EntityId(supplementary)));
    }

    private static String messageId(EntityId id) {
        TelemetryReading payload = new TelemetryReading(
                id, new EntityId("T-1"), "2026-01-01 00:00:00", BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO, "NORMAL");
        return TransportEnvelope.fromEmission("run", new SimulationRunner.Emission(
                id, SimulationRunner.SourceKind.SMART_METER, 0, payload)).messageId();
    }

    private static TopologySnapshot topology(
            List<Circuit> circuits,
            List<Transformer> transformers,
            List<SmartMeter> smartMeters,
            List<MacroMeter> macroMeters,
            List<FieldTerminal> fieldTerminals) {
        return new TopologySnapshot(circuits, transformers, smartMeters, macroMeters, fieldTerminals);
    }

    private static void assertReason(TopologyValidationException.Reason expected, Runnable action) {
        TopologyValidationException failure = assertThrows(TopologyValidationException.class, action::run);
        assertEquals(expected, failure.reason());
    }
}
