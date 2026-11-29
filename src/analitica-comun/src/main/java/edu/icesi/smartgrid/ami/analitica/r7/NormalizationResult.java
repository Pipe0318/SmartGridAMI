package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Immutable result for one device-month partition, including explicit rejections. */
public record NormalizationResult(DataVersion dataVersion, TopologyVersion topologyVersion,
                                 NormalizationPolicyVersion normalizationPolicyVersion,
                                 MeterId deviceId, MeterKind meterKind, YearMonth month,
                                 List<MonthlyEnergy> monthlyEnergies,
                                 List<RejectedObservation> rejectedObservations,
                                 List<NormalizationRejectionReason> partitionRejections,
                                 long acceptedCount, long duplicateCount,
                                 NormalizationProvenance provenance) {
    /**
     * Source-compatible constructor for callers that assemble result envelopes themselves.
     * Such results have no verifiable normalizer provenance and cannot enter the recommended R7 path.
     */
    public NormalizationResult(DataVersion dataVersion, TopologyVersion topologyVersion,
                               NormalizationPolicyVersion normalizationPolicyVersion,
                               MeterId deviceId, MeterKind meterKind, YearMonth month,
                               List<MonthlyEnergy> monthlyEnergies,
                               List<RejectedObservation> rejectedObservations,
                               List<NormalizationRejectionReason> partitionRejections,
                               long acceptedCount, long duplicateCount) {
        this(dataVersion, topologyVersion, normalizationPolicyVersion, deviceId, meterKind, month,
                monthlyEnergies, rejectedObservations, partitionRejections, acceptedCount, duplicateCount, null);
    }

    public NormalizationResult {
        Objects.requireNonNull(dataVersion, "dataVersion is required");
        Objects.requireNonNull(topologyVersion, "topologyVersion is required");
        Objects.requireNonNull(normalizationPolicyVersion, "normalizationPolicyVersion is required");
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(meterKind, "meterKind is required");
        Objects.requireNonNull(month, "month is required");
        monthlyEnergies = Objects.requireNonNull(monthlyEnergies, "monthlyEnergies is required").stream()
                .map(energy -> Objects.requireNonNull(energy, "monthlyEnergy is required"))
                .sorted(Comparator.comparing(energy -> energy.topologyAssociationId().value()))
                .toList();
        rejectedObservations = Objects.requireNonNull(rejectedObservations, "rejectedObservations is required").stream()
                .map(rejection -> Objects.requireNonNull(rejection, "rejected observation is required"))
                .sorted(Comparator.comparing((RejectedObservation rejection) -> rejection.observation().sourceRecordId())
                        .thenComparing(RejectedObservation::reason)
                        .thenComparing(rejection -> rejection.observation().toString()))
                .toList();
        partitionRejections = Objects.requireNonNull(partitionRejections, "partitionRejections is required").stream()
                .map(reason -> Objects.requireNonNull(reason, "partition rejection reason is required"))
                .sorted().toList();
        if (partitionRejections.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("partitionRejections cannot contain null");
        }
        if (acceptedCount < 0 || duplicateCount < 0 || duplicateCount > acceptedCount) {
            throw new IllegalArgumentException("normalization counts must be nonnegative and duplicates cannot exceed accepted rows");
        }
        if (monthlyEnergies.stream().anyMatch(energy -> !energy.deviceId().equals(deviceId)
                || energy.meterKind() != meterKind || !energy.month().equals(month)
                || !energy.normalizationPolicyVersion().equals(normalizationPolicyVersion))) {
            throw new IllegalArgumentException("monthly output row does not match its result envelope");
        }
        if (provenance != null && !provenance.matches(dataVersion, topologyVersion, normalizationPolicyVersion,
                deviceId, meterKind, month, monthlyEnergies, rejectedObservations, partitionRejections,
                acceptedCount, duplicateCount)) {
            throw new IllegalArgumentException("normalization provenance does not match its result envelope");
        }
    }

    public boolean hasVerifiedProvenance() {
        return provenance != null && provenance.matches(this);
    }

    NormalizationResult withProvenance(NormalizationProvenance issuedProvenance) {
        return new NormalizationResult(dataVersion, topologyVersion, normalizationPolicyVersion,
                deviceId, meterKind, month, monthlyEnergies, rejectedObservations, partitionRejections,
                acceptedCount, duplicateCount, issuedProvenance);
    }
}
