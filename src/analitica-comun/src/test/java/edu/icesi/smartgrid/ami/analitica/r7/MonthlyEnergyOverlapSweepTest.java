package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonthlyEnergyOverlapSweepTest {
    private static final YearMonth MONTH = YearMonth.of(2025, 1);
    private static final MeterId DEVICE = new MeterId("M-1");
    private static final TransformerId TRANSFORMER = new TransformerId("T-1");
    private static final CircuitId CIRCUIT = new CircuitId("C-1");
    private static final TopologyVersion TOPOLOGY_VERSION = new TopologyVersion("topology-v1");
    private static final NormalizationPolicyVersion NORMALIZATION = new NormalizationPolicyVersion("normalization-v1");
    private static final AssociationId ASSOCIATION = new AssociationId("A-1");
    private static final Instant START = MONTH.atDay(1).atStartOfDay(ZoneId.of("UTC")).toInstant();
    private static final EnergyNormalizationPolicy POLICY = new EnergyNormalizationPolicy(NORMALIZATION,
            NormalizationStrategy.INTERVAL_ENERGY, EnergySourceUnit.KILOWATT_HOUR,
            Optional.empty(), Optional.empty());

    @Test
    void intervalComponentsMatchIndependentPairwiseOracleAcrossShapesAndInputOrders() {
        List<IntervalEnergy> intervals = new ArrayList<>();
        intervals.add(interval("nested-outer", 0, 1000, 1));
        intervals.add(interval("nested-inner", 100, 200, 2));
        intervals.add(interval("chain-next", 900, 1300, 3));
        intervals.add(interval("chain-third", 1299, 1400, 4));
        intervals.add(interval("independent-left", 2000, 2100, 5));
        intervals.add(interval("independent-right", 2100, 2200, 6));
        assertMatchesOracle(intervals);

        List<IntervalEnergy> shuffled = new ArrayList<>(intervals);
        java.util.Collections.shuffle(shuffled, new Random(0x0A11CE));
        assertMatchesOracle(shuffled);
    }

    @Test
    void denseDeterministicPartitionsMarkEveryConflictingRecordWithoutEnumeratingPairsInProduction() {
        Random random = new Random(0x51A0BEEF);
        List<IntervalEnergy> intervals = new ArrayList<>();
        for (int index = 0; index < 1200; index++) {
            long start = random.nextInt(10_000);
            long duration = 1 + random.nextInt(900);
            intervals.add(interval("dense-" + index, start, start + duration, index + 1));
        }
        assertMatchesOracle(intervals);
    }

    @Test
    void contiguousAndExactDuplicateMeasurementsKeepTheirExistingNonOverlapSemantics() {
        IntervalEnergy first = interval("contiguous-1", 0, 60, 10);
        IntervalEnergy second = interval("contiguous-2", 60, 120, 11);
        NormalizationResult contiguous = normalize(List.of(first, second));
        assertFalse(contiguous.rejectedObservations().stream()
                .anyMatch(rejection -> rejection.reason() == NormalizationRejectionReason.INTERVAL_OVERLAP));
        assertFalse(contiguous.monthlyEnergies().getFirst().qualityFlags().contains(QualityFlag.INTERVAL_OVERLAP));

        IntervalEnergy duplicate = new IntervalEnergy(DEVICE, first.startInclusive(), first.endExclusive(),
                first.energy(), first.unit(), "contiguous-1-copy");
        NormalizationResult deduplicated = normalize(List.of(first, duplicate));
        assertEquals(1, deduplicated.duplicateCount());
        assertTrue(deduplicated.monthlyEnergies().getFirst().qualityFlags()
                .contains(QualityFlag.IDENTICAL_DUPLICATE_IGNORED));

        IntervalEnergy conflictingDuplicate = new IntervalEnergy(DEVICE, first.startInclusive(), first.endExclusive(),
                first.energy().add(BigDecimal.ONE), first.unit(), "contiguous-1-conflict");
        NormalizationResult duplicateConflict = normalize(List.of(first, conflictingDuplicate));
        assertTrue(duplicateConflict.rejectedObservations().stream().allMatch(rejection ->
                rejection.reason() == NormalizationRejectionReason.LOGICAL_DUPLICATE_CONFLICT));
    }

    private static void assertMatchesOracle(List<IntervalEnergy> input) {
        Set<String> expected = new HashSet<>();
        for (int left = 0; left < input.size(); left++) {
            for (int right = left + 1; right < input.size(); right++) {
                IntervalEnergy first = input.get(left);
                IntervalEnergy second = input.get(right);
                if (first.startInclusive().isBefore(second.endExclusive())
                        && second.startInclusive().isBefore(first.endExclusive())) {
                    expected.add(first.sourceRecordId());
                    expected.add(second.sourceRecordId());
                }
            }
        }
        NormalizationResult result = normalize(input);
        Set<String> actual = result.rejectedObservations().stream()
                .filter(rejection -> rejection.reason() == NormalizationRejectionReason.INTERVAL_OVERLAP)
                .map(rejection -> rejection.observation().sourceRecordId())
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(expected, actual);
        if (expected.isEmpty()) {
            assertFalse(result.monthlyEnergies().getFirst().qualityFlags().contains(QualityFlag.INTERVAL_OVERLAP));
        } else {
            assertEquals(EnergyQualityStatus.INVALID, result.monthlyEnergies().getFirst().qualityStatus());
            assertTrue(result.monthlyEnergies().getFirst().qualityFlags().contains(QualityFlag.INTERVAL_OVERLAP));
        }
    }

    private static NormalizationResult normalize(List<IntervalEnergy> observations) {
        TopologySnapshot topology = new TopologySnapshot(TOPOLOGY_VERSION,
                List.of(new Circuit(CIRCUIT)), List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(),
                List.of(new SmartMeter(DEVICE, ConsumerProfile.RESIDENTIAL)),
                List.of(new TopologyAssociation(ASSOCIATION, DEVICE, MeterKind.SMART_METER, TRANSFORMER,
                        Instant.parse("2020-01-01T00:00:00Z"), Optional.empty())));
        R7Policy r7Policy = new R7Policy(new R7PolicyVersion("r7-v1"), BigDecimal.ONE,
                BigDecimal.TEN, 2, 4, RoundingMode.HALF_EVEN);
        return new MonthlyEnergyNormalizer().normalize(new NormalizationRequest(
                new DataVersion("data-v1"), DEVICE, MeterKind.SMART_METER, MONTH,
                ZoneId.of("UTC"), topology, r7Policy, POLICY,
                new ArrayList<>(observations)));
    }

    private static IntervalEnergy interval(String id, long fromSeconds, long toSeconds, int energy) {
        return new IntervalEnergy(DEVICE, START.plusSeconds(fromSeconds), START.plusSeconds(toSeconds),
                BigDecimal.valueOf(energy), EnergySourceUnit.KILOWATT_HOUR, id);
    }
}
