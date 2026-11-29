package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.Arrays;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TopologyIndexReuseTest {
    @Test
    void requestContractsExposeAReusableIndexForTheirSnapshot() throws Exception {
        assertTrue(Arrays.stream(R7Request.class.getRecordComponents())
                .map(RecordComponent::getName).anyMatch("topologyIndex"::equals),
                "R7Request should own the index reused by its operations");
        assertDoesNotThrow(() -> NormalizationRequest.class.getConstructor(DataVersion.class, MeterId.class,
                MeterKind.class, java.time.YearMonth.class, java.time.ZoneId.class, TopologySnapshot.class,
                R7Policy.class, EnergyNormalizationPolicy.class,
                java.util.List.class, TopologyIndex.class));
    }

    @Test
    void immutableIndexProvidesDeterministicLookupsAndIsSharedByPartitionRequests() {
        CircuitId circuit = new CircuitId("C-01");
        TransformerId transformer = new TransformerId("T-01");
        MeterId smart = new MeterId("SM-01");
        MeterId macro = new MeterId("M-01");
        AssociationId smartJanuary = new AssociationId("A-SM-01");
        AssociationId smartFebruary = new AssociationId("A-SM-02");
        AssociationId macroJanuary = new AssociationId("A-M-01");
        Instant january = Instant.parse("2025-01-01T00:00:00Z");
        Instant february = Instant.parse("2025-02-01T00:00:00Z");
        Instant march = Instant.parse("2025-03-01T00:00:00Z");
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("topology-1"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)),
                List.of(new MacroMeter(macro)), List.of(SmartMeter.withUnknownProfile(smart)), List.of(
                new TopologyAssociation(macroJanuary, macro, MeterKind.TRANSFORMER_MACRO_METER,
                        transformer, january, Optional.of(february)),
                new TopologyAssociation(smartJanuary, smart, MeterKind.SMART_METER,
                        transformer, january, Optional.of(february)),
                new TopologyAssociation(smartFebruary, smart, MeterKind.SMART_METER,
                        transformer, february, Optional.of(march))));
        YearMonth firstMonth = YearMonth.of(2025, 1);
        TopologyIndex index = TopologyIndex.forSnapshot(topology);
        R7Request request = new R7Request(new DataVersion("data-1"), topology.topologyVersion(),
                new NormalizationPolicyVersion("normalization-1"), firstMonth, firstMonth.plusMonths(1),
                ZoneId.of("UTC"), topology, List.of(),
                new R7Policy(new R7PolicyVersion("r7-1"), BigDecimal.ONE, BigDecimal.TEN,
                        1, 6, RoundingMode.HALF_EVEN), List.of(), index);

        assertSame(index, request.topologyIndex());
        assertEquals(topology.circuits().getFirst(), index.circuit(circuit).orElseThrow());
        assertEquals(topology.transformers().getFirst(), index.transformer(transformer).orElseThrow());
        assertEquals(topology.smartMeters().getFirst(), index.smartMeter(smart).orElseThrow());
        assertEquals(topology.macroMeters().getFirst(), index.macroMeter(macro).orElseThrow());
        assertEquals(topology.associations().getFirst(), index.association(macroJanuary).orElseThrow());
        assertEquals(List.of(smartJanuary), index.associationsForMeterDuring(smart, january, february)
                .stream().map(TopologyAssociation::id).toList());
        assertEquals(List.of(smartFebruary), index.associationsForMeterDuring(smart, february, march)
                .stream().map(TopologyAssociation::id).toList());
        assertEquals(List.of(new Transformer(transformer, circuit)), index.transformersForCircuit(circuit));
        assertEquals(List.of(smart), index.smartMeterIdsForTransformerDuring(transformer, january, february));
        assertThrows(UnsupportedOperationException.class,
                () -> index.associationsForMeter(smart).clear());

        NormalizationRequest partition = new NormalizationRequest(new DataVersion("data-1"), smart,
                MeterKind.SMART_METER, firstMonth, ZoneId.of("UTC"), topology, request.policy(),
                new EnergyNormalizationPolicy(new NormalizationPolicyVersion("normalization-1"),
                        NormalizationStrategy.MONTHLY_AGGREGATE, EnergySourceUnit.KILOWATT_HOUR,
                        Optional.empty(), Optional.empty()), List.of(), index);
        assertSame(index, partition.topologyIndex());
    }

    @Test
    void transformerTemporalIndexMatchesIndependentScanForNestedAndOpenEndedAssignments() {
        CircuitId circuit = new CircuitId("C-INDEX");
        TransformerId transformer = new TransformerId("T-INDEX");
        Instant origin = Instant.parse("2020-01-01T00:00:00Z");
        Random random = new Random(0x70A0106);
        List<SmartMeter> meters = new java.util.ArrayList<>();
        List<TopologyAssociation> associations = new java.util.ArrayList<>();
        for (int index = 0; index < 900; index++) {
            MeterId meter = new MeterId("SM-" + index);
            meters.add(SmartMeter.withUnknownProfile(meter));
            Instant start = origin.plusSeconds(random.nextInt(400_000));
            Optional<Instant> end = index % 23 == 0 ? Optional.empty()
                    : Optional.of(start.plusSeconds(1 + random.nextInt(80_000)));
            associations.add(new TopologyAssociation(new AssociationId("A-" + index), meter,
                    MeterKind.SMART_METER, transformer, start, end));
        }
        TopologySnapshot topology = new TopologySnapshot(new TopologyVersion("topology-index-random"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)), List.of(),
                meters, associations);
        TopologyIndex index = TopologyIndex.forSnapshot(topology);
        for (int query = 0; query < 500; query++) {
            Instant start = origin.plusSeconds(random.nextInt(500_000));
            Instant end = start.plusSeconds(1 + random.nextInt(10_000));
            Set<AssociationId> expected = topology.associations().stream()
                    .filter(association -> association.effectiveFromInclusive().isBefore(end)
                            && (association.effectiveToExclusive().isEmpty()
                            || association.effectiveToExclusive().orElseThrow().isAfter(start)))
                    .map(TopologyAssociation::id).collect(java.util.stream.Collectors.toSet());
            Set<AssociationId> actual = index.associationsForTransformerDuring(transformer, start, end).stream()
                    .map(TopologyAssociation::id).collect(java.util.stream.Collectors.toSet());
            assertEquals(expected, actual);
        }

        List<SmartMeter> sparseQueryMeters = new java.util.ArrayList<>();
        List<TopologyAssociation> sparseQueryAssociations = new java.util.ArrayList<>();
        MeterId longLivedMeter = new MeterId("SM-LONG");
        sparseQueryMeters.add(SmartMeter.withUnknownProfile(longLivedMeter));
        sparseQueryAssociations.add(new TopologyAssociation(new AssociationId("A-LONG"), longLivedMeter,
                MeterKind.SMART_METER, transformer, origin, Optional.of(origin.plusSeconds(1_000_000))));
        for (int item = 0; item < 500; item++) {
            MeterId meter = new MeterId("SM-SHORT-" + item);
            sparseQueryMeters.add(SmartMeter.withUnknownProfile(meter));
            Instant shortStart = origin.plusSeconds(1 + item * 1_000L);
            sparseQueryAssociations.add(new TopologyAssociation(new AssociationId("A-SHORT-" + item), meter,
                    MeterKind.SMART_METER, transformer, shortStart, Optional.of(shortStart.plusSeconds(100))));
        }
        TopologySnapshot sparseQueryTopology = new TopologySnapshot(new TopologyVersion("topology-index-sparse"),
                List.of(new Circuit(circuit)), List.of(new Transformer(transformer, circuit)), List.of(),
                sparseQueryMeters, sparseQueryAssociations);
        TopologyIndex sparseQueryIndex = TopologyIndex.forSnapshot(sparseQueryTopology);
        assertEquals(List.of(new AssociationId("A-LONG")), sparseQueryIndex
                .associationsForTransformerDuring(transformer, origin.plusSeconds(900_000),
                        origin.plusSeconds(900_100)).stream().map(TopologyAssociation::id).toList());
    }
}
