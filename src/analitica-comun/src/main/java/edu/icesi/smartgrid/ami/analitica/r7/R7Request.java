package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Entrada inmutable para el cálculo futuro; esta tarea solo define y valida su contrato. */
public record R7Request(DataVersion dataVersion, TopologyVersion topologyVersion,
                        NormalizationPolicyVersion normalizationPolicyVersion,
                        YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
                        TopologySnapshot topology, List<MonthlyEnergy> monthlyEnergies, R7Policy policy,
                        List<NormalizationProvenance> normalizationProvenance,
                        TopologyIndex topologyIndex) {
    /**
     * Source-compatible constructor for callers that already provide monthly rows.
     * It cannot prove where those rows came from; integrations should use
     * {@link #fromNormalizationResults}.
     */
    public R7Request(DataVersion dataVersion, TopologyVersion topologyVersion,
                     NormalizationPolicyVersion normalizationPolicyVersion,
                     YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
                     TopologySnapshot topology, List<MonthlyEnergy> monthlyEnergies, R7Policy policy) {
        this(dataVersion, topologyVersion, normalizationPolicyVersion, firstMonth, lastMonth,
                reportingZone, topology, monthlyEnergies, policy, List.of(), TopologyIndex.forSnapshot(topology));
    }

    /** Source-compatible constructor for the provenance-aware request contract. */
    public R7Request(DataVersion dataVersion, TopologyVersion topologyVersion,
                     NormalizationPolicyVersion normalizationPolicyVersion,
                     YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
                     TopologySnapshot topology, List<MonthlyEnergy> monthlyEnergies, R7Policy policy,
                     List<NormalizationProvenance> normalizationProvenance) {
        this(dataVersion, topologyVersion, normalizationPolicyVersion, firstMonth, lastMonth,
                reportingZone, topology, monthlyEnergies, policy, normalizationProvenance,
                TopologyIndex.forSnapshot(topology));
    }

    public R7Request {
        Objects.requireNonNull(dataVersion, "dataVersion is required");
        Objects.requireNonNull(topologyVersion, "topologyVersion is required");
        Objects.requireNonNull(normalizationPolicyVersion, "normalizationPolicyVersion is required");
        Objects.requireNonNull(firstMonth, "firstMonth is required");
        Objects.requireNonNull(lastMonth, "lastMonth is required");
        Objects.requireNonNull(reportingZone, "reportingZone is required");
        Objects.requireNonNull(topology, "topology is required");
        Objects.requireNonNull(policy, "policy is required");
        Objects.requireNonNull(topologyIndex, "topologyIndex is required");
        if (!topologyIndex.isFor(topology)) {
            throw new IllegalArgumentException("topology index must be built for the exact request snapshot");
        }
        normalizationProvenance = List.copyOf(Objects.requireNonNull(
                normalizationProvenance, "normalizationProvenance is required"));
        if (firstMonth.isAfter(lastMonth)) {
            throw new IllegalArgumentException("firstMonth must be on or before lastMonth");
        }
        if (!topology.topologyVersion().equals(topologyVersion)) {
            throw new IllegalArgumentException("request topologyVersion must match its topology snapshot");
        }
        monthlyEnergies = Objects.requireNonNull(monthlyEnergies, "monthlyEnergies is required").stream()
                .map(energy -> Objects.requireNonNull(energy, "monthly energy is required"))
                .sorted(Comparator.comparing(MonthlyEnergy::month)
                        .thenComparing(energy -> energy.deviceId().value())
                        .thenComparing(energy -> energy.topologyAssociationId().value()))
                .toList();
        HashSet<MonthlyEnergyKey> rowKeys = new HashSet<>();
        for (MonthlyEnergy energy : monthlyEnergies) {
            if (energy.month().isBefore(firstMonth) || energy.month().isAfter(lastMonth)) {
                throw new IllegalArgumentException("monthly energy is outside the requested month range");
            }
            if (!energy.normalizationPolicyVersion().equals(normalizationPolicyVersion)) {
                throw new IllegalArgumentException("monthly energy uses a different normalization policy version");
            }
            MonthlyEnergyKey rowKey = new MonthlyEnergyKey(energy.month(), energy.deviceId(), energy.topologyAssociationId());
            if (!rowKeys.add(rowKey)) {
                throw new IllegalArgumentException("duplicate normalized energy row: " + rowKey);
            }
            validateAssociation(energy, topologyIndex, reportingZone);
        }
        if (!normalizationProvenance.isEmpty()) {
            validateNormalizationProvenance(normalizationProvenance, monthlyEnergies, dataVersion,
                    topologyVersion, normalizationPolicyVersion, firstMonth, lastMonth,
                    reportingZone, topology, policy, topologyIndex);
        }
    }

    /**
     * Builds an R7 request from the original normalizer envelopes, retaining opaque
     * provenance and rejecting missing, altered, or incompatible partition metadata.
     */
    public static R7Request fromNormalizationResults(
            DataVersion dataVersion, TopologyVersion topologyVersion,
            NormalizationPolicyVersion normalizationPolicyVersion,
            YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
            TopologySnapshot topology, List<NormalizationResult> normalizationResults,
            R7Policy policy) {
        Objects.requireNonNull(normalizationResults, "normalizationResults is required");
        if (normalizationResults.isEmpty()) {
            throw new IllegalArgumentException("at least one normalized partition is required to verify provenance");
        }
        List<MonthlyEnergy> energies = new ArrayList<>();
        List<NormalizationProvenance> provenance = new ArrayList<>();
        for (NormalizationResult result : normalizationResults) {
            Objects.requireNonNull(result, "normalization result is required");
            if (!result.hasVerifiedProvenance()) {
                throw new IllegalArgumentException("normalization result is missing verified provenance");
            }
            energies.addAll(result.monthlyEnergies());
            provenance.add(result.provenance());
        }
        return new R7Request(dataVersion, topologyVersion, normalizationPolicyVersion,
                firstMonth, lastMonth, reportingZone, topology, energies, policy, provenance,
                TopologyIndex.forSnapshot(topology));
    }

    public boolean hasVerifiedNormalizationProvenance() {
        return !normalizationProvenance.isEmpty();
    }

    private static void validateNormalizationProvenance(
            List<NormalizationProvenance> provenance, List<MonthlyEnergy> energies,
            DataVersion dataVersion, TopologyVersion topologyVersion,
            NormalizationPolicyVersion normalizationPolicyVersion,
            YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
            TopologySnapshot topology, R7Policy policy, TopologyIndex topologyIndex) {
        HashSet<NormalizationPartitionKey> partitions = new HashSet<>();
        List<MonthlyEnergy> normalizedRows = new ArrayList<>();
        for (NormalizationProvenance source : provenance) {
            if (!source.isAuthentic()) {
                throw new IllegalArgumentException("request contains untrusted normalization provenance");
            }
            if (!source.dataVersion().equals(dataVersion)) {
                throw new IllegalArgumentException("normalization partitions use different data versions");
            }
            if (!source.topologyVersion().equals(topologyVersion)
                    || !source.topologyVersion().equals(topologyIndex.topologyVersion())) {
                throw new IllegalArgumentException("normalization partitions use a different topology version");
            }
            if (!source.normalizationPolicyVersion().equals(normalizationPolicyVersion)) {
                throw new IllegalArgumentException("normalization partitions use a different normalization policy version");
            }
            if (!source.matchesRequestContext(topology, reportingZone, policy)) {
                throw new IllegalArgumentException("normalization partitions use a different topology snapshot, reporting zone, R7 policy version or coverage threshold");
            }
            if (source.month().isBefore(firstMonth) || source.month().isAfter(lastMonth)) {
                throw new IllegalArgumentException("normalization partition period is outside the R7 request range");
            }
            if (!partitions.add(new NormalizationPartitionKey(source.deviceId(), source.meterKind(), source.month()))) {
                throw new IllegalArgumentException("duplicate normalized device/month partition");
            }
            normalizedRows.addAll(source.monthlyEnergies());
        }
        normalizedRows.sort(MONTHLY_ENERGY_ORDER);
        if (!normalizedRows.equals(energies)) {
            throw new IllegalArgumentException("R7 monthly rows do not match their normalization provenance");
        }
    }

    private static final Comparator<MonthlyEnergy> MONTHLY_ENERGY_ORDER =
            Comparator.comparing(MonthlyEnergy::month)
                    .thenComparing(energy -> energy.deviceId().value())
                    .thenComparing(energy -> energy.topologyAssociationId().value());

    private static void validateAssociation(MonthlyEnergy energy, TopologyIndex topologyIndex, ZoneId zone) {
        TopologyAssociation association = topologyIndex.association(energy.topologyAssociationId())
                .orElseThrow(() -> new IllegalArgumentException("monthly energy references an unknown topology association"));
        if (!association.meterId().equals(energy.deviceId()) || association.meterKind() != energy.meterKind()
                || !association.transformerId().equals(energy.transformerId())) {
            throw new IllegalArgumentException("monthly energy conflicts with its topology association");
        }
        YearMonth month = energy.month();
        if (!association.intersects(month.atDay(1).atStartOfDay(zone).toInstant(),
                month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant())) {
            throw new IllegalArgumentException("monthly energy period does not intersect its topology association");
        }
    }

    private record NormalizationPartitionKey(MeterId meterId, MeterKind meterKind, YearMonth month) { }
    private record MonthlyEnergyKey(YearMonth month, MeterId meterId, AssociationId associationId) { }
}
