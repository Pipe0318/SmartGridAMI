package edu.icesi.smartgrid.ami.analitica.dataset;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackReader;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Strict RFC-4180-style CSV reader. It retains at most one record and one configured batch,
 * requires an explicit charset/delimiter, rejects malformed headers and reports wrong-width rows.
 */
public final class CsvStreamingReader {
    private final int maximumRecordCharacters;

    public CsvStreamingReader() {
        this(8 * 1024 * 1024);
    }

    public CsvStreamingReader(int maximumRecordCharacters) {
        if (maximumRecordCharacters < 1) {
            throw new IllegalArgumentException("maximumRecordCharacters must be positive");
        }
        this.maximumRecordCharacters = maximumRecordCharacters;
    }

    public CsvReadSummary read(Path source, Charset charset, char delimiter, int batchSize,
                               CsvBatchConsumer batchConsumer,
                               CsvDiagnosticConsumer diagnosticConsumer) throws IOException {
        return read(source, charset, delimiter, batchSize, ignored -> { }, batchConsumer, diagnosticConsumer);
    }

    public CsvReadSummary read(Path source, Charset charset, char delimiter, int batchSize,
                               CsvHeaderConsumer headerConsumer, CsvBatchConsumer batchConsumer,
                               CsvDiagnosticConsumer diagnosticConsumer) throws IOException {
        Objects.requireNonNull(source, "source is required");
        Objects.requireNonNull(charset, "charset is required");
        Objects.requireNonNull(headerConsumer, "headerConsumer is required");
        Objects.requireNonNull(batchConsumer, "batchConsumer is required");
        Objects.requireNonNull(diagnosticConsumer, "diagnosticConsumer is required");
        if (delimiter == '"' || delimiter == '\r' || delimiter == '\n' || delimiter == '\0') {
            throw new IllegalArgumentException("delimiter must be a visible non-quote character");
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize must be positive");
        }

        MessageDigest digest = sha256();
        try (InputStream file = Files.newInputStream(source);
             DigestInputStream digested = new DigestInputStream(file, digest);
             PushbackReader reader = new PushbackReader(new BufferedReader(new InputStreamReader(
                     digested, charset.newDecoder()
                             .onMalformedInput(CodingErrorAction.REPORT)
                             .onUnmappableCharacter(CodingErrorAction.REPORT))), 1)) {
            Position position = new Position();
            ParsedRecord header = nextRecord(reader, position, delimiter);
            if (header == null) {
                throw new CsvFormatException("CSV source is empty: " + source);
            }
            List<String> headers = validateHeaders(header.cells());
            headerConsumer.accept(headers);
            List<CsvRow> batch = new ArrayList<>(batchSize);
            long records = 0;
            long delivered = 0;
            long rejected = 0;
            long batches = 0;
            ParsedRecord parsed;
            while ((parsed = nextRecord(reader, position, delimiter)) != null) {
                records++;
                long dataRow = records;
                if (parsed.cells().size() != headers.size()) {
                    rejected++;
                    diagnosticConsumer.accept(new CsvDiagnostic(source, dataRow, parsed.startLine(),
                            "COLUMN_COUNT_MISMATCH", "expected " + headers.size() + " cells but found "
                            + parsed.cells().size(), parsed.cells()));
                    continue;
                }
                LinkedHashMap<String, String> fields = new LinkedHashMap<>();
                for (int index = 0; index < headers.size(); index++) {
                    fields.put(headers.get(index), parsed.cells().get(index));
                }
                batch.add(new CsvRow(dataRow, parsed.startLine(), fields));
                delivered++;
                if (batch.size() == batchSize) {
                    batchConsumer.accept(List.copyOf(batch));
                    batches++;
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                batchConsumer.accept(List.copyOf(batch));
                batches++;
            }
            SourceProvenance provenance = new SourceProvenance(source, charset.name(), delimiter,
                    HexFormat.of().formatHex(digest.digest()));
            return new CsvReadSummary(headers, records, delivered, rejected, batches, provenance);
        }
    }

    private List<String> validateHeaders(List<String> rawHeaders) throws CsvFormatException {
        List<String> headers = new ArrayList<>(rawHeaders);
        if (!headers.isEmpty() && headers.getFirst().startsWith("\uFEFF")) {
            headers.set(0, headers.getFirst().substring(1));
        }
        if (headers.isEmpty()) {
            throw new CsvFormatException("CSV header must contain at least one column");
        }
        for (int index = 0; index < headers.size(); index++) {
            String name = headers.get(index);
            if (name == null || name.isBlank()) {
                throw new CsvFormatException("CSV header contains an empty column at index " + index);
            }
            if (headers.subList(0, index).contains(name)) {
                throw new CsvFormatException("CSV header contains duplicate column: " + name);
            }
        }
        return List.copyOf(headers);
    }

    private ParsedRecord nextRecord(PushbackReader reader, Position position, char delimiter) throws IOException {
        List<String> cells = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        long startLine = position.line;
        boolean inQuotes = false;
        boolean afterQuote = false;
        boolean fieldStarted = false;
        boolean recordStarted = false;
        int recordCharacters = 0;

        while (true) {
            int read = reader.read();
            if (read < 0) {
                if (inQuotes) {
                    throw new CsvFormatException("unterminated quoted field at physical line " + startLine);
                }
                if (!recordStarted && cells.isEmpty() && field.isEmpty()) {
                    return null;
                }
                cells.add(field.toString());
                return new ParsedRecord(startLine, List.copyOf(cells));
            }
            char current = (char) read;
            if (++recordCharacters > maximumRecordCharacters) {
                throw new CsvFormatException("CSV record beginning at physical line " + startLine
                        + " exceeds the configured character limit " + maximumRecordCharacters);
            }

            if (inQuotes) {
                if (current == '"') {
                    int next = reader.read();
                    if (next == '"') {
                        field.append('"');
                        recordCharacters++;
                    } else {
                        inQuotes = false;
                        afterQuote = true;
                        if (next >= 0) reader.unread(next);
                    }
                } else if (current == '\r') {
                    int next = reader.read();
                    if (next == '\n') {
                        field.append("\r\n");
                        recordCharacters++;
                    } else {
                        field.append('\r');
                        if (next >= 0) reader.unread(next);
                    }
                    position.line++;
                } else if (current == '\n') {
                    field.append(current);
                    position.line++;
                } else {
                    field.append(current);
                }
                continue;
            }

            if (afterQuote) {
                if (current == delimiter) {
                    cells.add(field.toString());
                    field.setLength(0);
                    fieldStarted = false;
                    afterQuote = false;
                    recordStarted = true;
                    continue;
                }
                if (current == '\r' || current == '\n') {
                    consumeLineEnding(reader, current);
                    position.line++;
                    cells.add(field.toString());
                    return new ParsedRecord(startLine, List.copyOf(cells));
                }
                throw new CsvFormatException("unexpected character after closing quote at physical line "
                        + position.line);
            }

            if (current == '"') {
                if (fieldStarted || !field.isEmpty()) {
                    throw new CsvFormatException("quote inside unquoted field at physical line " + position.line);
                }
                inQuotes = true;
                fieldStarted = true;
                recordStarted = true;
            } else if (current == delimiter) {
                cells.add(field.toString());
                field.setLength(0);
                fieldStarted = false;
                recordStarted = true;
            } else if (current == '\r' || current == '\n') {
                consumeLineEnding(reader, current);
                position.line++;
                cells.add(field.toString());
                return new ParsedRecord(startLine, List.copyOf(cells));
            } else {
                field.append(current);
                fieldStarted = true;
                recordStarted = true;
            }
        }
    }

    private static void consumeLineEnding(PushbackReader reader, char current) throws IOException {
        if (current == '\r') {
            int next = reader.read();
            if (next >= 0 && next != '\n') reader.unread(next);
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("JVM does not provide SHA-256", impossible);
        }
    }

    @FunctionalInterface
    public interface CsvBatchConsumer {
        void accept(List<CsvRow> batch) throws IOException;
    }

    @FunctionalInterface
    public interface CsvHeaderConsumer {
        void accept(List<String> headers) throws IOException;
    }

    @FunctionalInterface
    public interface CsvDiagnosticConsumer {
        void accept(CsvDiagnostic diagnostic) throws IOException;
    }

    private static final class Position {
        private long line = 1;
    }

    private record ParsedRecord(long startLine, List<String> cells) { }

    public static final class CsvFormatException extends IOException {
        public CsvFormatException(String message) {
            super(message);
        }
    }
}
