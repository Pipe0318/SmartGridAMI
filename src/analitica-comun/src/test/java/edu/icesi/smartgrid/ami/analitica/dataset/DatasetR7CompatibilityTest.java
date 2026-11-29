package edu.icesi.smartgrid.ami.analitica.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.icesi.smartgrid.ami.analitica.r7.AssociationId;
import edu.icesi.smartgrid.ami.analitica.r7.Circuit;
import edu.icesi.smartgrid.ami.analitica.r7.CircuitId;
import edu.icesi.smartgrid.ami.analitica.r7.DataVersion;
import edu.icesi.smartgrid.ami.analitica.r7.EnergyNormalizationPolicy;
import edu.icesi.smartgrid.ami.analitica.r7.EnergyObservation;
import edu.icesi.smartgrid.ami.analitica.r7.EnergySourceUnit;
import edu.icesi.smartgrid.ami.analitica.r7.MacroMeter;
import edu.icesi.smartgrid.ami.analitica.r7.MeterId;
import edu.icesi.smartgrid.ami.analitica.r7.MeterKind;
import edu.icesi.smartgrid.ami.analitica.r7.MonthlyAggregate;
import edu.icesi.smartgrid.ami.analitica.r7.NormalizationPolicyVersion;
import edu.icesi.smartgrid.ami.analitica.r7.NormalizationResult;
import edu.icesi.smartgrid.ami.analitica.r7.NormalizationStrategy;
import edu.icesi.smartgrid.ami.analitica.r7.R7Policy;
import edu.icesi.smartgrid.ami.analitica.r7.R7PolicyVersion;
import edu.icesi.smartgrid.ami.analitica.r7.R7ProcessingContext;
import edu.icesi.smartgrid.ami.analitica.r7.SmartMeter;
import edu.icesi.smartgrid.ami.analitica.r7.TopologyAssociation;
import edu.icesi.smartgrid.ami.analitica.r7.TopologySnapshot;
import edu.icesi.smartgrid.ami.analitica.r7.TopologyVersion;
import edu.icesi.smartgrid.ami.analitica.r7.Transformer;
import edu.icesi.smartgrid.ami.analitica.r7.TransformerId;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Synthetic API-compatibility test; source headers below are not claimed to be docent columns. */
class DatasetR7CompatibilityTest {
    @TempDir
    Path temp;

    @Test
    void mapsOneBoundedCsvBatchToProvenanceAwareR7Partitions() throws IOException {
        Path source = temp.resolve("synthetic-monthly.csv");
        Files.writeString(source, "device,kind,month,kwh,record\n"
                + "MACRO,MACRO,2025-01,100,macro-1\n"
                + "SMART,SMART,2025-01,80,smart-1\n", StandardCharsets.UTF_8);
        CsvColumnMapping mapping = new CsvColumnMapping(Map.of(
                "device", "device", "kind", "kind", "month", "month", "energy", "kwh", "sourceId", "record"));
        List<EnergyObservation> observations = new ArrayList<>();
        DatasetProcessingSummary summary = new DatasetCsvProcessor().process(source,
                StandardCharsets.UTF_8, ',', 1, mapping,
                Set.of("device", "kind", "month", "energy", "sourceId"),
                (row, columns) -> {
                    MeterId meter = new MeterId(row.required(columns.columnFor("device")));
                    return new MonthlyAggregate(meter,
                            YearMonth.parse(row.required(columns.columnFor("month"))),
                            new BigDecimal(row.required(columns.columnFor("energy"))),
                            EnergySourceUnit.KILOWATT_HOUR,
                            row.required(columns.columnFor("sourceId")), true);
                }, observations::addAll, ignored -> { });

        assertEquals(2, summary.preparedRows());
        assertEquals(2, summary.outputBatches());
        assertEquals(0, summary.rejectedRows());

        YearMonth month = YearMonth.of(2025, 1);
        ZoneId zone = ZoneId.of("UTC");
        DataVersion data = new DataVersion("synthetic-dataset-v1");
        TopologyVersion topologyVersion = new TopologyVersion("synthetic-topology-v1");
        NormalizationPolicyVersion normalizationVersion = new NormalizationPolicyVersion("synthetic-normalization-v1");
        MeterId macroId = new MeterId("MACRO");
        MeterId smartId = new MeterId("SMART");
        TransformerId transformerId = new TransformerId("T-1");
        CircuitId circuitId = new CircuitId("C-1");
        TopologySnapshot topology = new TopologySnapshot(topologyVersion,
                List.of(new Circuit(circuitId)), List.of(new Transformer(transformerId, circuitId)),
                List.of(new MacroMeter(macroId)), List.of(SmartMeter.withUnknownProfile(smartId)), List.of(
                association("A-M", macroId, MeterKind.TRANSFORMER_MACRO_METER, transformerId),
                association("A-S", smartId, MeterKind.SMART_METER, transformerId)));
        R7Policy policy = new R7Policy(new R7PolicyVersion("synthetic-r7-v1"), BigDecimal.ONE,
                new BigDecimal("10"), 2, 6, RoundingMode.HALF_EVEN);
        R7ProcessingContext context = new R7ProcessingContext(data, topologyVersion, normalizationVersion,
                month, month, zone, topology, policy);
        EnergyNormalizationPolicy sourcePolicy = new EnergyNormalizationPolicy(normalizationVersion,
                NormalizationStrategy.MONTHLY_AGGREGATE, EnergySourceUnit.KILOWATT_HOUR,
                Optional.empty(), Optional.empty());
        List<NormalizationResult> partitions = observations.stream().map(observation -> {
            MonthlyAggregate aggregate = (MonthlyAggregate) observation;
            MeterKind kind = aggregate.deviceId().equals(macroId)
                    ? MeterKind.TRANSFORMER_MACRO_METER : MeterKind.SMART_METER;
            return context.normalize(aggregate.deviceId(), kind, month, sourcePolicy, List.of(aggregate));
        }).toList();

        assertTrue(partitions.stream().allMatch(NormalizationResult::hasVerifiedProvenance));
        assertEquals(0, new BigDecimal("20").compareTo(context.balanceTransformer(
                transformerId, month, partitions).balance().lossKwh()));
    }

    private static TopologyAssociation association(String id, MeterId meter, MeterKind kind,
                                                   TransformerId transformer) {
        return new TopologyAssociation(new AssociationId(id), meter, kind, transformer,
                Instant.parse("2020-01-01T00:00:00Z"), Optional.empty());
    }
}
