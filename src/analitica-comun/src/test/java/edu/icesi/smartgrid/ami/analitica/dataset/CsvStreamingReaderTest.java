package edu.icesi.smartgrid.ami.analitica.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvStreamingReaderTest {
    @TempDir
    Path temp;

    @Test
    void streamsQuotedUnicodeRecordsInBoundedBatchesAndKeepsSourcePosition() throws IOException {
        Path source = temp.resolve("telemetry.csv");
        Files.writeString(source, "\uFEFFdevice;description;value\r\n"
                + "M-1;\"uno; dos\";1.5\r\n"
                + "M-2;\"línea 1\nlínea 2\";2\r\n"
                + "M-3;normal;3", StandardCharsets.UTF_8);
        List<List<CsvRow>> batches = new ArrayList<>();
        List<CsvDiagnostic> rejected = new ArrayList<>();

        CsvReadSummary summary = new CsvStreamingReader().read(source, StandardCharsets.UTF_8, ';', 2,
                batch -> batches.add(batch), rejected::add);

        assertEquals(List.of("device", "description", "value"), summary.headers());
        assertEquals(3, summary.dataRecords());
        assertEquals(3, summary.deliveredRecords());
        assertEquals(0, summary.rejectedRecords());
        assertEquals(2, summary.deliveredBatches());
        assertEquals("uno; dos", batches.getFirst().getFirst().required("description"));
        assertEquals("línea 1\nlínea 2", batches.getFirst().get(1).required("description"));
        assertEquals(3, batches.getFirst().get(1).physicalLineNumber());
        assertEquals("M-3", batches.getLast().getFirst().required("device"));
        assertEquals(64, summary.sha256().length());
        assertEquals(source.toAbsolutePath().normalize(), summary.provenance().source());
        assertEquals("UTF-8", summary.provenance().charset());
        assertEquals(';', summary.provenance().delimiter());
        assertTrue(rejected.isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> batches.getFirst().getFirst().fields().put("x", "y"));
    }

    @Test
    void rejectsWrongWidthRowsWithPositionAndReconciledCounts() throws IOException {
        Path source = temp.resolve("mixed.csv");
        Files.writeString(source, "id,value\nA,1\nB\nC,3\n", StandardCharsets.UTF_8);
        List<CsvRow> accepted = new ArrayList<>();
        List<CsvDiagnostic> diagnostics = new ArrayList<>();

        CsvReadSummary summary = new CsvStreamingReader().read(source, StandardCharsets.UTF_8, ',', 10,
                accepted::addAll, diagnostics::add);

        assertEquals(3, summary.dataRecords());
        assertEquals(2, summary.deliveredRecords());
        assertEquals(1, summary.rejectedRecords());
        assertEquals(summary.dataRecords(), summary.deliveredRecords() + summary.rejectedRecords());
        assertEquals("B", diagnostics.getFirst().cells().getFirst());
        assertEquals("COLUMN_COUNT_MISMATCH", diagnostics.getFirst().code());
        assertEquals(2, diagnostics.getFirst().dataRecordNumber());
        assertEquals(3, diagnostics.getFirst().physicalLineNumber());
        assertEquals(List.of("A", "C"), accepted.stream().map(row -> row.required("id")).toList());
    }

    @Test
    void rejectsDuplicateOrEmptyHeadersBeforeDeliveringData() throws IOException {
        Path source = temp.resolve("duplicate-header.csv");
        Files.writeString(source, "id,id\nA,B\n", StandardCharsets.UTF_8);

        CsvStreamingReader.CsvFormatException exception = assertThrows(
                CsvStreamingReader.CsvFormatException.class,
                () -> new CsvStreamingReader().read(source, StandardCharsets.UTF_8, ',', 1,
                        ignored -> { }, ignored -> { }));

        assertTrue(exception.getMessage().contains("duplicate column"));
    }

    @Test
    void failsExplicitlyOnMalformedQuotingAndInvalidEncoding() throws IOException {
        Path malformed = temp.resolve("malformed.csv");
        Files.writeString(malformed, "id,note\nA,un\"closed\n", StandardCharsets.UTF_8);
        assertThrows(CsvStreamingReader.CsvFormatException.class,
                () -> new CsvStreamingReader().read(malformed, StandardCharsets.UTF_8, ',', 1,
                        ignored -> { }, ignored -> { }));

        Path invalidUtf8 = temp.resolve("invalid-utf8.csv");
        Files.write(invalidUtf8, new byte[]{'i', 'd', '\n', (byte) 0xC3, 0x28, '\n'});
        assertThrows(IOException.class,
                () -> new CsvStreamingReader().read(invalidUtf8, StandardCharsets.UTF_8, ',', 1,
                        ignored -> { }, ignored -> { }));
    }

    @Test
    void failsIfConfiguredDelimiterIsNotExplicitlyUsable() {
        Path source = temp.resolve("unused.csv");
        assertThrows(IllegalArgumentException.class,
                () -> new CsvStreamingReader().read(source, StandardCharsets.UTF_8, '"', 10,
                        ignored -> { }, ignored -> { }));
    }

    @Test
    void mapsRowsWithExplicitRolesAndQuarantinesConversionAndShapeErrors() throws IOException {
        Path source = temp.resolve("mapped.csv");
        Files.writeString(source, "meter,energy\nM1,2.50\nM2,not-number\nM3,1.25,extra\n",
                StandardCharsets.UTF_8);
        CsvColumnMapping mapping = new CsvColumnMapping(Map.of("device", "meter", "reading", "energy"));
        List<BigDecimal> output = new ArrayList<>();
        List<CsvDiagnostic> quarantine = new ArrayList<>();

        DatasetProcessingSummary summary = new DatasetCsvProcessor().process(source,
                StandardCharsets.UTF_8, ',', 8, mapping, Set.of("device", "reading"),
                (row, columns) -> {
                    try {
                        return new BigDecimal(row.required(columns.columnFor("reading")));
                    } catch (NumberFormatException invalid) {
                        throw new RecordMappingException("INVALID_DECIMAL", "mapped value is not decimal");
                    }
                }, output::addAll, quarantine::add);

        assertEquals(List.of(new BigDecimal("2.50")), output);
        assertEquals(3, summary.inputRows());
        assertEquals(1, summary.preparedRows());
        assertEquals(2, summary.rejectedRows());
        assertEquals(1, summary.outputBatches());
        assertEquals(summary.inputRows(), summary.preparedRows() + summary.rejectedRows());
        assertTrue(quarantine.stream().map(CsvDiagnostic::code).toList()
                .containsAll(List.of("INVALID_DECIMAL", "COLUMN_COUNT_MISMATCH")));
        assertEquals(64, summary.sourceSha256().length());
        assertEquals(source.toAbsolutePath().normalize(), summary.provenance().source());
    }

    @Test
    void validatesConfiguredColumnsBeforeReadingAnyData() throws IOException {
        Path source = temp.resolve("missing-mapped-column.csv");
        Files.writeString(source, "meter,value\nM1,2\n", StandardCharsets.UTF_8);
        CsvColumnMapping mapping = new CsvColumnMapping(Map.of("device", "meter", "reading", "energy"));
        List<String> output = new ArrayList<>();

        assertThrows(CsvStreamingReader.CsvFormatException.class,
                () -> new DatasetCsvProcessor().process(source, StandardCharsets.UTF_8, ',', 2,
                        mapping, Set.of("device", "reading"), (row, columns) -> row.required("meter"),
                        output::addAll, ignored -> { }));
        assertTrue(output.isEmpty());
    }
}
