package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TopologyValidationEquivalenceTest {
    private static final CircuitId CIRCUIT = new CircuitId("C-01");
    private static final Instant ORIGIN = Instant.parse("2025-01-01T00:00:00Z");

    @Test
    void intervalConflictSemanticsCoverHalfOpenNestedAndIndependentGroups() {
        MeterId smart = new MeterId("SM-01");
        MeterId otherSmart = new MeterId("SM-02");
        MeterId macro1 = new MeterId("M-01");
        MeterId macro2 = new MeterId("M-02");
        TransformerId t1 = new TransformerId("T-01");
        TransformerId t2 = new TransformerId("T-02");

        assertAccepted(List.of(
                smartAssociation("A-01", smart, t1, 0, 10),
                smartAssociation("A-02", smart, t1, 10, 20),
                smartAssociation("A-03", otherSmart, t1, 0, 20)));
        assertRejected(List.of(
                smartAssociation("A-01", smart, t1, 0, 20),
                smartAssociation("A-02", smart, t2, 5, 6)));
        assertRejected(List.of(
                macroAssociation("A-01", macro1, t1, 0, 20),
                macroAssociation("A-02", macro2, t1, 5, 10)));
        assertRejected(List.of(
                macroAssociation("A-01", macro1, t1, 0, 20),
                macroAssociation("A-02", macro1, t2, 5, 10)));
        assertRejected(List.of(
                smartAssociation("A-01", smart, t1, 0, 30),
                smartAssociation("A-02", smart, t1, 2, 8),
                smartAssociation("A-03", smart, t2, 10, 15),
                smartAssociation("A-04", smart, t1, 20, 40)));
    }

    @Test
    void deterministicGeneratedSnapshotsMatchIndependentPairwiseOracle() {
        Random random = new Random(0x5A17C0DEL);
        List<Circuit> circuits = List.of(new Circuit(CIRCUIT));
        List<Transformer> transformers = List.of(
                new Transformer(new TransformerId("T-01"), CIRCUIT),
                new Transformer(new TransformerId("T-02"), CIRCUIT),
                new Transformer(new TransformerId("T-03"), CIRCUIT));
        List<SmartMeter> smartMeters = new ArrayList<>();
        List<MacroMeter> macroMeters = new ArrayList<>();
        for (int i = 0; i < 12; i++) smartMeters.add(SmartMeter.withUnknownProfile(new MeterId("SM-" + i)));
        for (int i = 0; i < 5; i++) macroMeters.add(new MacroMeter(new MeterId("M-" + i)));

        for (int trial = 0; trial < 400; trial++) {
            int associationCount = random.nextInt(36);
            List<TopologyAssociation> associations = new ArrayList<>();
            for (int i = 0; i < associationCount; i++) {
                MeterKind kind = random.nextInt(4) == 0
                        ? MeterKind.TRANSFORMER_MACRO_METER : MeterKind.SMART_METER;
                MeterId meter = kind == MeterKind.SMART_METER
                        ? smartMeters.get(random.nextInt(smartMeters.size())).id()
                        : macroMeters.get(random.nextInt(macroMeters.size())).id();
                TransformerId transformer = transformers.get(random.nextInt(transformers.size())).id();
                int startHours = random.nextInt(49) - 24;
                int durationHours = 1 + random.nextInt(72);
                Instant start = ORIGIN.plusSeconds(startHours * 3600L);
                Optional<Instant> end = random.nextInt(12) == 0
                        ? Optional.empty() : Optional.of(start.plusSeconds(durationHours * 3600L));
                associations.add(new TopologyAssociation(new AssociationId("A-" + trial + "-" + i),
                        meter, kind, transformer, start, end));
            }

            boolean expectedRejected = pairwiseConflictOracle(associations);
            boolean actualRejected = rejectedBySnapshot(circuits, transformers, macroMeters, smartMeters, associations);
            assertEquals(expectedRejected, actualRejected, "generated topology trial " + trial);
        }
    }

    @Test
    void sparseTopologyWithThousandsOfIndependentMetersIsAccepted() {
        int associationCount = 2_500;
        List<SmartMeter> smartMeters = new ArrayList<>(associationCount);
        List<TopologyAssociation> associations = new ArrayList<>(associationCount);
        TransformerId transformer = new TransformerId("T-01");
        for (int i = 0; i < associationCount; i++) {
            MeterId meter = new MeterId("SM-" + i);
            smartMeters.add(SmartMeter.withUnknownProfile(meter));
            associations.add(smartAssociation("A-" + i, meter, transformer, 0, 24));
        }

        TopologySnapshot snapshot = new TopologySnapshot(new TopologyVersion("generated"),
                List.of(new Circuit(CIRCUIT)), List.of(new Transformer(transformer, CIRCUIT)),
                List.of(), smartMeters, associations);

        assertEquals(associationCount, snapshot.associations().size());
    }

    private static boolean pairwiseConflictOracle(List<TopologyAssociation> associations) {
        for (int left = 0; left < associations.size(); left++) {
            TopologyAssociation a = associations.get(left);
            for (int right = left + 1; right < associations.size(); right++) {
                TopologyAssociation b = associations.get(right);
                boolean overlaps = (b.effectiveToExclusive().isEmpty()
                        || a.effectiveFromInclusive().isBefore(b.effectiveToExclusive().orElseThrow()))
                        && (a.effectiveToExclusive().isEmpty()
                        || b.effectiveFromInclusive().isBefore(a.effectiveToExclusive().orElseThrow()));
                boolean sameMeter = a.meterId().equals(b.meterId());
                boolean competingMacro = a.meterKind() == MeterKind.TRANSFORMER_MACRO_METER
                        && b.meterKind() == MeterKind.TRANSFORMER_MACRO_METER
                        && a.transformerId().equals(b.transformerId());
                if (overlaps && (sameMeter || competingMacro)) return true;
            }
        }
        return false;
    }

    private static boolean rejectedBySnapshot(List<Circuit> circuits, List<Transformer> transformers,
                                              List<MacroMeter> macroMeters, List<SmartMeter> smartMeters,
                                              List<TopologyAssociation> associations) {
        try {
            new TopologySnapshot(new TopologyVersion("generated"), circuits, transformers,
                    macroMeters, smartMeters, associations);
            return false;
        } catch (IllegalArgumentException exception) {
            return true;
        }
    }

    private static void assertAccepted(List<TopologyAssociation> associations) {
        assertEquals(false, rejectedBySnapshot(topologyCircuits(), topologyTransformers(),
                List.of(new MacroMeter(new MeterId("M-01")), new MacroMeter(new MeterId("M-02"))),
                List.of(SmartMeter.withUnknownProfile(new MeterId("SM-01")),
                        SmartMeter.withUnknownProfile(new MeterId("SM-02"))), associations));
    }

    private static void assertRejected(List<TopologyAssociation> associations) {
        assertEquals(true, rejectedBySnapshot(topologyCircuits(), topologyTransformers(),
                List.of(new MacroMeter(new MeterId("M-01")), new MacroMeter(new MeterId("M-02"))),
                List.of(SmartMeter.withUnknownProfile(new MeterId("SM-01")),
                        SmartMeter.withUnknownProfile(new MeterId("SM-02"))), associations));
    }

    private static List<Circuit> topologyCircuits() { return List.of(new Circuit(CIRCUIT)); }
    private static List<Transformer> topologyTransformers() {
        return List.of(new Transformer(new TransformerId("T-01"), CIRCUIT),
                new Transformer(new TransformerId("T-02"), CIRCUIT));
    }

    private static TopologyAssociation smartAssociation(String id, MeterId meter,
                                                        TransformerId transformer, int startHour, int endHour) {
        return association(id, meter, MeterKind.SMART_METER, transformer, startHour, endHour);
    }

    private static TopologyAssociation macroAssociation(String id, MeterId meter,
                                                        TransformerId transformer, int startHour, int endHour) {
        return association(id, meter, MeterKind.TRANSFORMER_MACRO_METER, transformer, startHour, endHour);
    }

    private static TopologyAssociation association(String id, MeterId meter, MeterKind kind,
                                                   TransformerId transformer, int startHour, int endHour) {
        return new TopologyAssociation(new AssociationId(id), meter, kind, transformer,
                ORIGIN.plusSeconds(startHour * 3600L), Optional.of(ORIGIN.plusSeconds(endHour * 3600L)));
    }
}
