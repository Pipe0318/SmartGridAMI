package edu.icesi.smartgrid.ami.simulador.scenario;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import java.time.Instant;
import java.util.Objects;

/** Immutable logical field report, intentionally separate from electrical telemetry. */
public final class FieldReport {
    private final EntityId terminalId;
    private final ReportKind reportKind;
    private final AffectedAssetKind affectedAssetKind;
    private final EntityId affectedAssetId;
    private final Instant reportedAt;

    private FieldReport(
            EntityId terminalId,
            ReportKind reportKind,
            EntityId affectedAssetId,
            Instant reportedAt) {
        this.terminalId = terminalId;
        this.reportKind = reportKind;
        this.affectedAssetKind = reportKind.affectedAssetKind();
        this.affectedAssetId = affectedAssetId;
        this.reportedAt = reportedAt;
    }

    public static FieldReport fromTopology(
            TopologySnapshot topology,
            EntityId terminalId,
            ReportKind reportKind,
            EntityId affectedAssetId,
            Instant reportedAt) {
        validateAgainstTopology(topology, terminalId, reportKind, affectedAssetId, reportedAt);
        return new FieldReport(terminalId, reportKind, affectedAssetId, reportedAt);
    }

    static void validateAgainstTopology(
            TopologySnapshot topology,
            EntityId terminalId,
            ReportKind reportKind,
            EntityId affectedAssetId,
            Instant reportedAt) {
        Objects.requireNonNull(topology, "topology").requireFieldTerminal(Objects.requireNonNull(terminalId, "terminalId"));
        Objects.requireNonNull(reportKind, "reportKind");
        Objects.requireNonNull(affectedAssetId, "affectedAssetId");
        Objects.requireNonNull(reportedAt, "reportedAt");
        if (reportKind.affectedAssetKind() == AffectedAssetKind.TRANSFORMER) {
            topology.requireTransformer(affectedAssetId);
        }
    }

    public EntityId terminalId() {
        return terminalId;
    }

    public ReportKind reportKind() {
        return reportKind;
    }

    public AffectedAssetKind affectedAssetKind() {
        return affectedAssetKind;
    }

    public EntityId affectedAssetId() {
        return affectedAssetId;
    }

    public Instant reportedAt() {
        return reportedAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof FieldReport report)) {
            return false;
        }
        return terminalId.equals(report.terminalId)
                && reportKind == report.reportKind
                && affectedAssetKind == report.affectedAssetKind
                && affectedAssetId.equals(report.affectedAssetId)
                && reportedAt.equals(report.reportedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(terminalId, reportKind, affectedAssetKind, affectedAssetId, reportedAt);
    }

    @Override
    public String toString() {
        return "FieldReport[terminalId=" + terminalId
                + ", reportKind=" + reportKind
                + ", affectedAssetKind=" + affectedAssetKind
                + ", affectedAssetId=" + affectedAssetId
                + ", reportedAt=" + reportedAt + ']';
    }

    public enum ReportKind {
        PRIMARY_FUSE_BLOWN(AffectedAssetKind.PRIMARY_FUSE),
        DIELECTRIC_OIL_DEGRADATION(AffectedAssetKind.TRANSFORMER),
        SERVICE_CONNECTION_TAMPERING(AffectedAssetKind.SERVICE_CONNECTION),
        TRANSFORMER_OVERLOADED(AffectedAssetKind.TRANSFORMER);

        private final AffectedAssetKind affectedAssetKind;

        ReportKind(AffectedAssetKind affectedAssetKind) {
            this.affectedAssetKind = affectedAssetKind;
        }

        public AffectedAssetKind affectedAssetKind() {
            return affectedAssetKind;
        }
    }

    public enum AffectedAssetKind {
        PRIMARY_FUSE,
        TRANSFORMER,
        SERVICE_CONNECTION
    }
}
