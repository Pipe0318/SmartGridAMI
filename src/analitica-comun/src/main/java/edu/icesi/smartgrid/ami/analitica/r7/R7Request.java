package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Entrada inmutable para el cálculo futuro; esta tarea solo define y valida su contrato. */
public record R7Request(DataVersion dataVersion, TopologyVersion topologyVersion,
                        NormalizationPolicyVersion normalizationPolicyVersion,
                        YearMonth firstMonth, YearMonth lastMonth, ZoneId reportingZone,
                        TopologySnapshot topology, List<MonthlyEnergy> monthlyEnergies, R7Policy policy) {
    public R7Request {
        Objects.requireNonNull(dataVersion, "dataVersion is required");
        Objects.requireNonNull(topologyVersion, "topologyVersion is required");
        Objects.requireNonNull(normalizationPolicyVersion, "normalizationPolicyVersion is required");
        Objects.requireNonNull(firstMonth, "firstMonth is required");
        Objects.requireNonNull(lastMonth, "lastMonth is required");
        Objects.requireNonNull(reportingZone, "reportingZone is required");
        Objects.requireNonNull(topology, "topology is required");
        Objects.requireNonNull(policy, "policy is required");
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
            validateAssociation(energy, topology, reportingZone);
        }
    }

    private static void validateAssociation(MonthlyEnergy energy, TopologySnapshot topology, ZoneId zone) {
        TopologyAssociation association = topology.associations().stream()
                .filter(candidate -> candidate.id().equals(energy.topologyAssociationId()))
                .findFirst()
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

    private record MonthlyEnergyKey(YearMonth month, MeterId meterId, AssociationId associationId) { }
}
