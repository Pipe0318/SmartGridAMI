package edu.icesi.smartgrid.ami.analitica.dataset;

import java.nio.file.Path;
import java.util.Objects;

/** Source identity and decoding contract for one complete CSV read. */
public record SourceProvenance(Path source, String charset, char delimiter, String sha256) {
    public SourceProvenance {
        source = Objects.requireNonNull(source, "source is required").toAbsolutePath().normalize();
        charset = Objects.requireNonNull(charset, "charset is required");
        sha256 = Objects.requireNonNull(sha256, "sha256 is required");
        if (charset.isBlank() || !sha256.matches("[0-9a-f]{64}") || delimiter == '"'
                || delimiter == '\r' || delimiter == '\n' || delimiter == '\0') {
            throw new IllegalArgumentException("source provenance metadata is invalid");
        }
    }
}
