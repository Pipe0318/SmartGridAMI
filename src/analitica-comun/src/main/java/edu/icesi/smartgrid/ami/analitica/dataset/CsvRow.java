package edu.icesi.smartgrid.ami.analitica.dataset;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** One validated CSV data record with source position retained for diagnostics and provenance. */
public record CsvRow(long dataRecordNumber, long physicalLineNumber, Map<String, String> fields) {
    public CsvRow {
        if (dataRecordNumber < 1 || physicalLineNumber < 1) {
            throw new IllegalArgumentException("record and line numbers must be positive");
        }
        Objects.requireNonNull(fields, "fields are required");
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public String required(String column) {
        Objects.requireNonNull(column, "column is required");
        if (!fields.containsKey(column)) {
            throw new IllegalArgumentException("mapped column is absent from CSV header: " + column);
        }
        return fields.get(column);
    }
}
