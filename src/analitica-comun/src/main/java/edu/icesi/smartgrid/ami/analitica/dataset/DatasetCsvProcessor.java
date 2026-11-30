package edu.icesi.smartgrid.ami.analitica.dataset;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.LongAdder;

/**
 * Maps CSV rows to reusable prepared records in bounded batches. The sink is supplied by the caller;
 * this component has no database, filesystem staging, or destination-specific behavior.
 */
public final class DatasetCsvProcessor {
    private final CsvStreamingReader reader;

    public DatasetCsvProcessor() {
        this(new CsvStreamingReader());
    }

    public DatasetCsvProcessor(CsvStreamingReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader is required");
    }

    public <T> DatasetProcessingSummary process(Path source, Charset charset, char delimiter, int batchSize,
                                                CsvColumnMapping mapping, Set<String> requiredRoles,
                                                CsvRowMapper<T> mapper, CsvOutputBatchConsumer<T> output,
                                                CsvStreamingReader.CsvDiagnosticConsumer quarantine)
            throws IOException {
        Objects.requireNonNull(mapping, "mapping is required");
        Objects.requireNonNull(requiredRoles, "requiredRoles is required");
        Objects.requireNonNull(mapper, "mapper is required");
        Objects.requireNonNull(output, "output is required");
        Objects.requireNonNull(quarantine, "quarantine is required");
        LongAdder mappingRejected = new LongAdder();
        LongAdder prepared = new LongAdder();
        LongAdder outputBatches = new LongAdder();
        CsvReadSummary scan = reader.read(source, charset, delimiter, batchSize,
                headers -> {
                    try {
                        mapping.requireRoles(requiredRoles, headers);
                    } catch (IllegalArgumentException invalidMapping) {
                        throw new CsvStreamingReader.CsvFormatException(invalidMapping.getMessage());
                    }
                },
                rows -> {
                    List<T> accepted = new ArrayList<>(rows.size());
                    for (CsvRow row : rows) {
                        try {
                            T mapped = Objects.requireNonNull(mapper.map(row, mapping),
                                    "row mapper returned null");
                            accepted.add(mapped);
                        } catch (RecordMappingException invalid) {
                            mappingRejected.increment();
                            quarantine.accept(new CsvDiagnostic(source, row.dataRecordNumber(),
                                    row.physicalLineNumber(), invalid.code(), invalid.getMessage(),
                                    List.copyOf(row.fields().values())));
                        }
                    }
                    if (!accepted.isEmpty()) {
                        output.accept(List.copyOf(accepted));
                        prepared.add(accepted.size());
                        outputBatches.increment();
                    }
                },
                quarantine);
        long rejected = scan.rejectedRecords() + mappingRejected.sum();
        return new DatasetProcessingSummary(scan.headers(), scan.dataRecords(), prepared.sum(), rejected,
                outputBatches.sum(), scan.provenance());
    }

    @FunctionalInterface
    public interface CsvOutputBatchConsumer<T> {
        void accept(List<T> batch) throws IOException;
    }
}
