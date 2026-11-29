package edu.icesi.smartgrid.ami.analitica.dataset;

import java.util.List;
import java.util.Objects;

/** Reconciled result of one mapped streaming pass over a source CSV. */
public record DatasetProcessingSummary(List<String> headers, long inputRows, long preparedRows,
                                       long rejectedRows, long outputBatches, SourceProvenance provenance) {
    public DatasetProcessingSummary {
        headers = List.copyOf(Objects.requireNonNull(headers, "headers are required"));
        if (inputRows < 0 || preparedRows < 0 || rejectedRows < 0 || outputBatches < 0
                || inputRows != preparedRows + rejectedRows) {
            throw new IllegalArgumentException("row counters must be non-negative and reconcile");
        }
        Objects.requireNonNull(provenance, "provenance is required");
    }

    public String sourceSha256() { return provenance.sha256(); }
}
