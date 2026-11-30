package edu.icesi.smartgrid.ami.simulador.scenario;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.generation.EmissionPlan;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import java.time.Instant;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

/** Creates a lazy report-only stream from an explicit caller-owned schedule. */
public final class FieldReportGenerator {
    private FieldReportGenerator() {}

    public static Iterator<FieldReport> generate(
            TopologySnapshot topology, EntityId terminalId, List<ScheduledReport> schedule) {
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(topology, "topology").requireFieldTerminal(Objects.requireNonNull(terminalId, "terminalId"));
        List<ScheduledReport> input = List.copyOf(schedule);
        for (ScheduledReport report : input) {
            Objects.requireNonNull(report, "scheduled report");
            FieldReport.validateAgainstTopology(
                    topology, terminalId, report.reportKind(), report.affectedAssetId(), report.reportedAt());
        }
        Iterator<FieldReport> source = new Iterator<>() {
            private int index;

            @Override
            public boolean hasNext() {
                return index < input.size();
            }

            @Override
            public FieldReport next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                ScheduledReport scheduled = input.get(index++);
                return FieldReport.fromTopology(topology, terminalId, scheduled.reportKind(),
                        scheduled.affectedAssetId(), scheduled.reportedAt());
            }
        };
        return new PlannedFieldReports(source, input.size());
    }

    private record PlannedFieldReports(Iterator<FieldReport> delegate, long plannedSourceMessages)
            implements Iterator<FieldReport>, EmissionPlan {
        private PlannedFieldReports {
            Objects.requireNonNull(delegate, "delegate");
        }

        @Override
        public boolean hasNext() {
            return delegate.hasNext();
        }

        @Override
        public FieldReport next() {
            return delegate.next();
        }

        @Override
        public long intentionallySuppressedMessages() {
            return 0;
        }
    }

    public record ScheduledReport(
            FieldReport.ReportKind reportKind,
            EntityId affectedAssetId,
            Instant reportedAt) {
        public ScheduledReport {
            Objects.requireNonNull(reportKind, "reportKind");
            Objects.requireNonNull(affectedAssetId, "affectedAssetId");
            Objects.requireNonNull(reportedAt, "reportedAt");
        }
    }
}
