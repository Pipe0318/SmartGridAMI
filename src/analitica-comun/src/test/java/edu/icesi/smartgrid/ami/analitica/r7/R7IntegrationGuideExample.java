package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Complete executable sample mirrored by auditoria/12-guia-integracion-r7.md. */
public final class R7IntegrationGuideExample {
    private static final DataVersion DATA = new DataVersion("synthetic-integration-v1");
    private static final TopologyVersion TOPOLOGY_VERSION = new TopologyVersion("topology-v1");
    private static final NormalizationPolicyVersion NORMALIZATION =
            new NormalizationPolicyVersion("normalization-v0.1");
    private static final YearMonth JAN = YearMonth.of(2025, 1);
    private static final YearMonth MAR = JAN.plusMonths(2);
    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final MeterId MACRO = new MeterId("M-MACRO");
    private static final MeterId SMART = new MeterId("M-SMART");
    private static final TransformerId TRANSFORMER = new TransformerId("T-1");
    private static final CircuitId CIRCUIT = new CircuitId("C-1");
    private static final R7Policy POLICY = new R7Policy(new R7PolicyVersion("r7-policy-v0.1"),
            BigDecimal.ONE, new BigDecimal("10"), 2, 6, RoundingMode.HALF_EVEN);
    private static final EnergyNormalizationPolicy SOURCE_POLICY = new EnergyNormalizationPolicy(
            NORMALIZATION, NormalizationStrategy.MONTHLY_AGGREGATE,
            EnergySourceUnit.KILOWATT_HOUR, Optional.empty(), Optional.empty());

    private R7IntegrationGuideExample() { }

    public static void main(String[] args) { run(); }

    public static void run() {
        TopologySnapshot topology = topology();
        TopologyIndex index = TopologyIndex.forSnapshot(topology);
        R7ProcessingContext context = new R7ProcessingContext(DATA, TOPOLOGY_VERSION,
                NORMALIZATION, JAN, MAR, ZONE, topology, index, POLICY);
        runBatch(context, topology);
        runStreaming(context);
        runMissingMonth(context);
    }

    private static void runBatch(R7ProcessingContext context, TopologySnapshot topology) {
        List<NormalizationResult> allPartitions = new ArrayList<>();
        for (YearMonth month = JAN; !month.isAfter(MAR); month = month.plusMonths(1)) {
            allPartitions.addAll(normalizeMonth(context, month));
        }
        R7Request request = R7Request.fromNormalizationResults(DATA, TOPOLOGY_VERSION,
                NORMALIZATION, JAN, MAR, ZONE, topology, allPartitions, POLICY);
        require(request.hasVerifiedNormalizationProvenance(), "verified provenance required");

        List<TransformerMonthlyBalance> transformers = new ArrayList<>();
        List<CircuitMonthlyBalance> circuits = new ArrayList<>();
        for (YearMonth month = JAN; !month.isAfter(MAR); month = month.plusMonths(1)) {
            YearMonth requestedMonth = month;
            List<NormalizationResult> monthRows = allPartitions.stream()
                    .filter(result -> result.month().equals(requestedMonth)).toList();
            transformers.add(context.balanceTransformers(month, monthRows).getFirst().balance());
            circuits.add(context.balanceCircuits(month, monthRows).getFirst().balance());
        }
        R7Result raw = new R7Result(DATA, TOPOLOGY_VERSION, NORMALIZATION,
                POLICY.policyVersion(), ZONE, JAN, MAR, transformers, circuits);
        R7Result classified = new EnergyClassificationService().classify(raw, request);
        require(classified.transformerBalances().get(0).classification() == EnergyClassification.WATCH,
                "first above-threshold month starts a streak");
        require(classified.transformerBalances().get(1).classification() == EnergyClassification.CRITICAL,
                "second above-threshold month reaches the sample streak");

        expectRejected(() -> R7Request.fromNormalizationResults(new DataVersion("other-data"),
                        TOPOLOGY_VERSION, NORMALIZATION, JAN, MAR, ZONE,
                        topology, allPartitions, POLICY),
                "normalized rows cannot be relabeled with another data version");
    }

    private static void runStreaming(R7ProcessingContext context) {
        R7StreamingClassifier classifier = new R7StreamingClassifier();
        R7ClassificationCursor transformerCursor = classifier.startTransformer(context, TRANSFORMER);
        R7ClassificationCursor circuitCursor = classifier.startCircuit(context, CIRCUIT);
        int monthIndex = 0;
        for (YearMonth month = JAN; !month.isAfter(MAR); month = month.plusMonths(1), monthIndex++) {
            List<NormalizationResult> monthRows = normalizeMonth(context, month);
            R7ClassifiedPartition<TransformerMonthlyBalance> transformerStep = classifier.classify(
                    context.balanceTransformer(TRANSFORMER, month, monthRows), transformerCursor);
            R7ClassifiedPartition<CircuitMonthlyBalance> circuitStep = classifier.classify(
                    context.balanceCircuit(CIRCUIT, month, monthRows), circuitCursor);
            EnergyClassification expected = monthIndex == 0
                    ? EnergyClassification.WATCH : EnergyClassification.CRITICAL;
            require(transformerStep.balance().classification() == expected,
                    "transformer streak must continue across streaming calls");
            require(circuitStep.balance().classification() == expected,
                    "circuit streak must continue across streaming calls");
            transformerCursor = transformerStep.nextCursor();
            circuitCursor = circuitStep.nextCursor();
            // monthRows become unreachable here before the next month is normalized.
        }
        require(transformerCursor.isComplete() && circuitCursor.isComplete(), "all months must be consumed");
    }

    private static void runMissingMonth(R7ProcessingContext context) {
        R7StreamingClassifier classifier = new R7StreamingClassifier();
        R7ClassificationCursor cursor = classifier.startTransformer(context, TRANSFORMER);
        List<NormalizationResult> januaryRows = normalizeMonth(context, JAN);
        R7ClassifiedPartition<TransformerMonthlyBalance> january = classifier.classify(
                context.balanceTransformer(TRANSFORMER, JAN, januaryRows), cursor);
        cursor = january.nextCursor();
        R7ClassifiedPartition<TransformerMonthlyBalance> february = classifier.classify(
                context.missingTransformer(TRANSFORMER, JAN.plusMonths(1)), cursor);
        cursor = february.nextCursor();
        List<NormalizationResult> marchRows = normalizeMonth(context, MAR);
        R7ClassifiedPartition<TransformerMonthlyBalance> march = classifier.classify(
                context.balanceTransformer(TRANSFORMER, MAR, marchRows), cursor);
        require(february.balance().classification() == EnergyClassification.NOT_EVALUABLE,
                "a missing month is not evaluable");
        require(march.balance().classification() == EnergyClassification.WATCH,
                "missing data resets the streak");

        List<NormalizationResult> januaryPartitions = normalizeMonth(context, JAN);
        expectRejected(() -> context.balanceTransformer(TRANSFORMER, JAN,
                        List.of(januaryPartitions.getFirst(), januaryPartitions.getFirst())),
                "duplicate device-month partitions must be rejected");
    }

    private static List<NormalizationResult> normalizeMonth(R7ProcessingContext context, YearMonth month) {
        String smartKwh = switch (month.getMonthValue()) {
            case 1 -> "80";
            case 2 -> "70";
            default -> "60";
        };
        return List.of(normalize(context, MACRO, MeterKind.TRANSFORMER_MACRO_METER,
                        month, "100", "macro-" + month),
                normalize(context, SMART, MeterKind.SMART_METER, month,
                        smartKwh, "smart-" + month));
    }

    private static NormalizationResult normalize(R7ProcessingContext context, MeterId meter,
                                                 MeterKind kind, YearMonth month,
                                                 String kwh, String recordId) {
        return context.normalize(meter, kind, month, SOURCE_POLICY,
                List.of(new MonthlyAggregate(meter, month, new BigDecimal(kwh),
                        EnergySourceUnit.KILOWATT_HOUR, recordId, true)));
    }

    private static TopologySnapshot topology() {
        return new TopologySnapshot(TOPOLOGY_VERSION, List.of(new Circuit(CIRCUIT)),
                List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(new MacroMeter(MACRO)),
                List.of(new SmartMeter(SMART, ConsumerProfile.RESIDENTIAL)), List.of(
                association("A-M", MACRO, MeterKind.TRANSFORMER_MACRO_METER),
                association("A-S", SMART, MeterKind.SMART_METER)));
    }

    private static TopologyAssociation association(String id, MeterId meter, MeterKind kind) {
        return new TopologyAssociation(new AssociationId(id), meter, kind, TRANSFORMER,
                Instant.parse("2020-01-01T00:00:00Z"), Optional.empty());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void expectRejected(Runnable action, String message) {
        try {
            action.run();
            throw new IllegalStateException(message);
        } catch (IllegalArgumentException expected) {
            // The boundary rejected incompatible or duplicate input.
        }
    }
}
