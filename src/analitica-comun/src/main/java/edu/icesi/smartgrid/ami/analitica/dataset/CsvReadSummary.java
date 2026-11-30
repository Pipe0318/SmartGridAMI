package edu.icesi.smartgrid.ami.analitica.dataset;

import java.util.List;
import java.util.Objects;

/** Counts and byte digest for one complete, successful streaming pass over a CSV source. */
public record CsvReadSummary(List<String> headers, long dataRecords, long deliveredRecords,
                             long rejectedRecords, long deliveredBatches, SourceProvenance provenance) {
    public CsvReadSummary {
        headers = List.copyOf(Objects.requireNonNull(headers, "headers are required"));
        if (dataRecords < 0 || deliveredRecords < 0 || rejectedRecords < 0 || deliveredBatches < 0
                || dataRecords != deliveredRecords + rejectedRecords) {
            throw new IllegalArgumentException("CSV counters must be non-negative and reconcile");
        }
        Objects.requireNonNull(provenance, "provenance is required");
    }

    public String sha256() { return provenance.sha256(); }
}
