package edu.icesi.smartgrid.ami.analitica.dataset;

import java.util.Objects;

/** Expected row-level conversion/validation failure eligible for explicit quarantine. */
public final class RecordMappingException extends Exception {
    private final String code;

    public RecordMappingException(String code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code is required");
        if (code.isBlank()) throw new IllegalArgumentException("code must not be blank");
    }

    public String code() { return code; }
}
