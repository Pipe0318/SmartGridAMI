package edu.icesi.smartgrid.ami.analitica.dataset;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** Explicitly rejected CSV record; raw cell values are available to an external quarantine sink. */
public record CsvDiagnostic(Path source, long dataRecordNumber, long physicalLineNumber,
                            String code, String detail, List<String> cells) {
    public CsvDiagnostic {
        Objects.requireNonNull(source, "source is required");
        if (dataRecordNumber < 1 || physicalLineNumber < 1) {
            throw new IllegalArgumentException("record and line numbers must be positive");
        }
        code = Objects.requireNonNull(code, "code is required");
        detail = Objects.requireNonNull(detail, "detail is required");
        cells = List.copyOf(Objects.requireNonNull(cells, "cells are required"));
    }
}
