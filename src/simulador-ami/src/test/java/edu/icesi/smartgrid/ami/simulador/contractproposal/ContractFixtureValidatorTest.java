package edu.icesi.smartgrid.ami.simulador.contractproposal;

import static edu.icesi.smartgrid.ami.simulador.contractproposal.ContractFixtureValidator.Reason;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.Test;

class ContractFixtureValidatorTest {
    private static final String RESOURCE_ROOT = "/contract-proposal/";
    private static final ObjectMapper JSON = new ObjectMapper(
            JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    @Test
    void acceptsNormalAndCriticalTelemetryFixtures() throws IOException {
        JsonNode normal = fixture("r12.valid.normal.json");
        JsonNode critical = fixture("r12.valid.critical.json");

        assertDoesNotThrow(() -> ContractFixtureValidator.validateTelemetry(normal));
        assertDoesNotThrow(() -> ContractFixtureValidator.validateTelemetry(critical));
        assertEquals("NORMAL", normal.path("payload").path("event_code").asText());
        assertEquals("VOLTAGE_DROP", critical.path("payload").path("event_code").asText());
        assertEquals(7, normal.path("payload").size(), "R12 is exactly seven fields");
    }

    @Test
    void acceptsFieldReportFixtureThroughSeparateLogicalShape() throws IOException {
        JsonNode report = fixture("field-report.valid.fuse.json");
        JsonNode payload = report.path("payload");

        assertDoesNotThrow(() -> ContractFixtureValidator.validateFieldReport(report));
        assertEquals(5, payload.size());
        assertFalse(payload.has("meter_id"));
        assertFalse(payload.has("voltage_rms"));
        assertFalse(payload.has("active_power"));
        assertFalse(payload.has("cumulative_kwh"));
        assertEquals("FIELD_TERMINAL", report.path("metadata").path("source_kind").asText());
    }

    @Test
    void rejectsExistingInvalidFixturesForTheirExpectedReasons() throws IOException {
        ContractFixtureValidator.FixtureViolation telemetryFailure = assertThrows(
                ContractFixtureValidator.FixtureViolation.class,
                () -> ContractFixtureValidator.validateTelemetry(fixture("r12.invalid.calendar-date.json")));
        assertEquals(Reason.INVALID_TIMESTAMP, telemetryFailure.reason());
        assertEquals("timestamp", telemetryFailure.field());

        ContractFixtureValidator.FixtureViolation reportFailure = assertThrows(
                ContractFixtureValidator.FixtureViolation.class,
                () -> ContractFixtureValidator.validateFieldReport(
                        fixture("field-report.invalid.missing-terminal.json")));
        assertEquals(Reason.EMPTY_OR_INVALID_ID, reportFailure.reason());
        assertEquals("terminal_id", reportFailure.field());
    }

    @Test
    void requiresEveryR12FieldAndRejectsAdditionalPayloadFields() throws IOException {
        for (String field : List.of("meter_id", "transformer_id", "timestamp", "voltage_rms",
                "active_power", "cumulative_kwh", "event_code")) {
            ObjectNode candidate = mutableFixture("r12.valid.normal.json");
            ((ObjectNode) candidate.path("payload")).remove(field);
            assertReason(Reason.MISSING_FIELD, () -> ContractFixtureValidator.validateTelemetry(candidate));
        }

        ObjectNode extra = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) extra.path("payload")).put("device_type", "SMART_METER");
        assertReason(Reason.UNEXPECTED_FIELD, () -> ContractFixtureValidator.validateTelemetry(extra));
    }

    @Test
    void requiresExpectedJsonTypesForMeasurementsAndMetadata() throws IOException {
        ObjectNode measurement = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) measurement.path("payload")).put("voltage_rms", "120.0");
        assertReason(Reason.WRONG_TYPE, () -> ContractFixtureValidator.validateTelemetry(measurement));

        ObjectNode sequence = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) sequence.path("metadata")).put("sequence_number", 1.5);
        assertReason(Reason.WRONG_TYPE, () -> ContractFixtureValidator.validateTelemetry(sequence));

        ObjectNode stringId = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) stringId.path("metadata")).put("message_id", 99);
        assertReason(Reason.WRONG_TYPE, () -> ContractFixtureValidator.validateTelemetry(stringId));
    }

    @Test
    void acceptsStrictLeapDayAndProvisionalNumericBoundaryValues() throws IOException {
        ObjectNode candidate = mutableFixture("r12.valid.normal.json");
        ObjectNode payload = (ObjectNode) candidate.path("payload");
        payload.put("timestamp", "2024-02-29 23:59:59");
        payload.put("voltage_rms", 0.0);
        payload.put("active_power", -0.125);
        payload.put("cumulative_kwh", 0.0);
        ((ObjectNode) candidate.path("metadata")).put("sequence_number", 1);

        assertDoesNotThrow(() -> ContractFixtureValidator.validateTelemetry(candidate));
    }

    @Test
    void rejectsMalformedAndImpossibleTimestampsStrictly() throws IOException {
        for (String timestamp : List.of(
                "2026-02-30 10:00:00",
                "2026-02-29 10:00:00",
                "2026-01-15T15:00:00Z",
                "2026-1-15 15:00:00",
                "2026-01-15 24:00:00")) {
            ObjectNode candidate = mutableFixture("r12.valid.normal.json");
            ((ObjectNode) candidate.path("payload")).put("timestamp", timestamp);
            assertReason(Reason.INVALID_TIMESTAMP, () -> ContractFixtureValidator.validateTelemetry(candidate));
        }
    }

    @Test
    void rejectsBlankControlledOrOverlongIdentifiers() throws IOException {
        ObjectNode blank = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) blank.path("payload")).put("meter_id", "  \t");
        assertReason(Reason.EMPTY_OR_INVALID_ID, () -> ContractFixtureValidator.validateTelemetry(blank));

        ObjectNode control = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) control.path("payload")).put("transformer_id", "T-1\u0001");
        assertReason(Reason.EMPTY_OR_INVALID_ID, () -> ContractFixtureValidator.validateTelemetry(control));

        ObjectNode tooLong = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) tooLong.path("payload")).put("meter_id", "M".repeat(129));
        assertReason(Reason.IDENTIFIER_TOO_LONG, () -> ContractFixtureValidator.validateTelemetry(tooLong));

        ObjectNode atLimit = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) atLimit.path("payload")).put("meter_id", "M".repeat(128));
        assertDoesNotThrow(() -> ContractFixtureValidator.validateTelemetry(atLimit));
    }

    @Test
    void rejectsInvalidMeasurementRangesAndNonFiniteValues() throws IOException {
        ObjectNode negativeVoltage = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) negativeVoltage.path("payload")).put("voltage_rms", -0.01);
        assertReason(Reason.NEGATIVE_MEASUREMENT,
                () -> ContractFixtureValidator.validateTelemetry(negativeVoltage));

        ObjectNode negativeEnergy = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) negativeEnergy.path("payload")).put("cumulative_kwh", -1.0);
        assertReason(Reason.NEGATIVE_MEASUREMENT,
                () -> ContractFixtureValidator.validateTelemetry(negativeEnergy));

        ObjectNode infinity = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) infinity.path("payload")).put("active_power", Double.POSITIVE_INFINITY);
        assertReason(Reason.NON_FINITE_MEASUREMENT,
                () -> ContractFixtureValidator.validateTelemetry(infinity));

        ObjectNode nan = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) nan.path("payload")).put("voltage_rms", Double.NaN);
        assertReason(Reason.NON_FINITE_MEASUREMENT, () -> ContractFixtureValidator.validateTelemetry(nan));
    }

    @Test
    void validatesCandidateEventCatalogWithoutApplyingPendingThresholds() throws IOException {
        for (String event : List.of("NORMAL", "VOLTAGE_DROP", "OVERLOAD", "LAST_GASP", "TAMPER",
                "OVERVOLTAGE", "POWER_OUTAGE")) {
            ObjectNode candidate = mutableFixture("r12.valid.normal.json");
            ((ObjectNode) candidate.path("payload")).put("event_code", event);
            assertDoesNotThrow(() -> ContractFixtureValidator.validateTelemetry(candidate), event);
        }

        ObjectNode unknown = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) unknown.path("payload")).put("event_code", "OFFICIAL_CODE_NOT_CONFIRMED");
        assertReason(Reason.UNKNOWN_ENUM_VALUE, () -> ContractFixtureValidator.validateTelemetry(unknown));
    }

    @Test
    void enforcesCorrelationMetadataAndSourceKindConsistency() throws IOException {
        ObjectNode blankRun = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) blankRun.path("metadata")).put("run_id", "");
        assertReason(Reason.EMPTY_OR_INVALID_ID, () -> ContractFixtureValidator.validateTelemetry(blankRun));

        ObjectNode zeroSequence = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) zeroSequence.path("metadata")).put("sequence_number", 0);
        assertReason(Reason.INVALID_SEQUENCE, () -> ContractFixtureValidator.validateTelemetry(zeroSequence));

        ObjectNode reportSource = mutableFixture("r12.valid.normal.json");
        ((ObjectNode) reportSource.path("metadata")).put("source_kind", "FIELD_TERMINAL");
        assertReason(Reason.SOURCE_KIND_MISMATCH,
                () -> ContractFixtureValidator.validateTelemetry(reportSource));
    }

    @Test
    void rejectsFieldReportsWithTelemetryFieldsOrInconsistentAssetKind() throws IOException {
        ObjectNode telemetryField = mutableFixture("field-report.valid.fuse.json");
        ((ObjectNode) telemetryField.path("payload")).put("voltage_rms", 120.0);
        assertReason(Reason.UNEXPECTED_FIELD,
                () -> ContractFixtureValidator.validateFieldReport(telemetryField));

        ObjectNode mismatch = mutableFixture("field-report.valid.fuse.json");
        ((ObjectNode) mismatch.path("payload")).put("affected_asset_kind", "TRANSFORMER");
        assertReason(Reason.MISMATCHED_ASSET_KIND,
                () -> ContractFixtureValidator.validateFieldReport(mismatch));

        ObjectNode wrongSource = mutableFixture("field-report.valid.fuse.json");
        ((ObjectNode) wrongSource.path("metadata")).put("source_kind", "SMART_METER");
        assertReason(Reason.SOURCE_KIND_MISMATCH,
                () -> ContractFixtureValidator.validateFieldReport(wrongSource));
    }

    @Test
    void rejectsUnexpectedFieldReportKind() throws IOException {
        ObjectNode candidate = mutableFixture("field-report.valid.fuse.json");
        ((ObjectNode) candidate.path("payload")).put("report_kind", "UNAPPROVED_REPORT");
        assertReason(Reason.UNKNOWN_ENUM_VALUE,
                () -> ContractFixtureValidator.validateFieldReport(candidate));
    }

    private static void assertReason(Reason expected, Runnable validation) {
        ContractFixtureValidator.FixtureViolation failure = assertThrows(
                ContractFixtureValidator.FixtureViolation.class, validation::run);
        assertEquals(expected, failure.reason());
    }

    private static ObjectNode mutableFixture(String name) throws IOException {
        JsonNode fixture = fixture(name);
        assertTrue(fixture instanceof ObjectNode);
        return (ObjectNode) fixture.deepCopy();
    }

    private static JsonNode fixture(String name) throws IOException {
        try (InputStream input = ContractFixtureValidatorTest.class
                .getResourceAsStream(RESOURCE_ROOT + name)) {
            assertNotNull(input, "Maven test resource missing: " + name);
            return JSON.readTree(input);
        }
    }
}
