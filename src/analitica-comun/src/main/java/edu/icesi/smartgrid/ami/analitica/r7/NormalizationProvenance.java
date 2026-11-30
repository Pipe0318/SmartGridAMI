package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/** Opaque, immutable evidence that binds a normalized partition to its source envelope. */
public final class NormalizationProvenance {
    private static final Object NORMALIZER_SEAL = new Object();

    private final Object seal;
    private final Snapshot snapshot;
    private final TopologySnapshot topologySnapshot;
    private final ZoneId reportingZone;
    private final R7Policy r7Policy;

    private NormalizationProvenance(NormalizationResult result, TopologySnapshot topologySnapshot,
                                   ZoneId reportingZone, R7Policy r7Policy) {
        this.seal = NORMALIZER_SEAL;
        this.snapshot = Snapshot.from(result);
        this.topologySnapshot = Objects.requireNonNull(topologySnapshot, "topologySnapshot is required");
        this.reportingZone = Objects.requireNonNull(reportingZone, "reportingZone is required");
        this.r7Policy = Objects.requireNonNull(r7Policy, "r7Policy is required");
    }

    static NormalizationProvenance issue(NormalizationResult result, TopologySnapshot topologySnapshot,
                                         ZoneId reportingZone, R7Policy r7Policy) {
        Objects.requireNonNull(result, "normalization result is required");
        if (result.provenance() != null) {
            throw new IllegalArgumentException("provenance can only be issued for a fresh normalization result");
        }
        if (!result.topologyVersion().equals(topologySnapshot.topologyVersion())) {
            throw new IllegalArgumentException("provenance topology does not match the result version");
        }
        return new NormalizationProvenance(result, topologySnapshot, reportingZone, r7Policy);
    }

    public DataVersion dataVersion() { return snapshot.dataVersion(); }
    public TopologyVersion topologyVersion() { return snapshot.topologyVersion(); }
    public NormalizationPolicyVersion normalizationPolicyVersion() {
        return snapshot.normalizationPolicyVersion();
    }
    public MeterId deviceId() { return snapshot.deviceId(); }
    public MeterKind meterKind() { return snapshot.meterKind(); }
    public YearMonth month() { return snapshot.month(); }
    public ZoneId reportingZone() { return reportingZone; }
    public R7Policy r7Policy() { return r7Policy; }

    boolean isAuthentic() {
        return seal == NORMALIZER_SEAL;
    }

    boolean matches(NormalizationResult result) {
        return isAuthentic() && snapshot.equals(Snapshot.from(result));
    }

    boolean matchesContext(TopologySnapshot expectedTopology, ZoneId expectedReportingZone,
                           R7Policy expectedR7Policy) {
        return isAuthentic() && topologySnapshot == expectedTopology
                && reportingZone.equals(expectedReportingZone) && r7Policy.equals(expectedR7Policy);
    }

    boolean matchesRequestContext(TopologySnapshot expectedTopology, ZoneId expectedReportingZone,
                                  R7Policy expectedR7Policy) {
        return isAuthentic() && topologySnapshot == expectedTopology
                && reportingZone.equals(expectedReportingZone)
                && r7Policy.policyVersion().equals(expectedR7Policy.policyVersion())
                && r7Policy.minimumCoverageFraction().compareTo(expectedR7Policy.minimumCoverageFraction()) == 0;
    }

    boolean matches(DataVersion dataVersion, TopologyVersion topologyVersion,
                    NormalizationPolicyVersion normalizationPolicyVersion,
                    MeterId deviceId, MeterKind meterKind, YearMonth month,
                    List<MonthlyEnergy> monthlyEnergies,
                    List<RejectedObservation> rejectedObservations,
                    List<NormalizationRejectionReason> partitionRejections,
                    long acceptedCount, long duplicateCount) {
        return isAuthentic() && snapshot.equals(new Snapshot(dataVersion, topologyVersion,
                normalizationPolicyVersion, deviceId, meterKind, month, monthlyEnergies,
                rejectedObservations, partitionRejections, acceptedCount, duplicateCount));
    }

    List<MonthlyEnergy> monthlyEnergies() {
        return snapshot.monthlyEnergies();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof NormalizationProvenance provenance
                && isAuthentic() && provenance.isAuthentic() && snapshot.equals(provenance.snapshot)
                && topologySnapshot.equals(provenance.topologySnapshot)
                && reportingZone.equals(provenance.reportingZone) && r7Policy.equals(provenance.r7Policy);
    }

    @Override
    public int hashCode() {
        return isAuthentic() ? Objects.hash(snapshot, topologySnapshot,
                reportingZone, r7Policy) : System.identityHashCode(this);
    }

    @Override
    public String toString() {
        return "NormalizationProvenance[dataVersion=" + dataVersion()
                + ", topologyVersion=" + topologyVersion()
                + ", normalizationPolicyVersion=" + normalizationPolicyVersion()
                + ", deviceId=" + deviceId() + ", meterKind=" + meterKind() + ", month=" + month()
                + ", reportingZone=" + reportingZone + ", r7Policy=" + r7Policy.policyVersion() + "]";
    }

    private record Snapshot(DataVersion dataVersion, TopologyVersion topologyVersion,
                            NormalizationPolicyVersion normalizationPolicyVersion,
                            MeterId deviceId, MeterKind meterKind, YearMonth month,
                            List<MonthlyEnergy> monthlyEnergies,
                            List<RejectedObservation> rejectedObservations,
                            List<NormalizationRejectionReason> partitionRejections,
                            long acceptedCount, long duplicateCount) {
        private static Snapshot from(NormalizationResult result) {
            return new Snapshot(result.dataVersion(), result.topologyVersion(), result.normalizationPolicyVersion(),
                    result.deviceId(), result.meterKind(), result.month(), result.monthlyEnergies(),
                    result.rejectedObservations(), result.partitionRejections(), result.acceptedCount(),
                    result.duplicateCount());
        }
    }
}
