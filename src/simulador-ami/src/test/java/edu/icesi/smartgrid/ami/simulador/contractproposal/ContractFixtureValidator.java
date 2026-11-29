package edu.icesi.smartgrid.ami.simulador.contractproposal;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Test-only validator for provisional fixture policy; it is not production contract code. */
final class ContractFixtureValidator {
    private static final Set<String> ENVELOPE_FIELDS = Set.of("metadata", "payload");
    private static final Set<String> METADATA_FIELDS =
            Set.of("message_id", "run_id", "source_kind", "sequence_number");
    private static final Set<String> R12_FIELDS = Set.of(
            "meter_id", "transformer_id", "timestamp", "voltage_rms",
            "active_power", "cumulative_kwh", "event_code");
    private static final Set<String> REPORT_FIELDS = Set.of(
            "terminal_id", "affected_asset_kind", "affected_asset_id",
            "reported_at", "report_kind");
    private static final Set<String> TELEMETRY_SOURCES = Set.of("SMART_METER", "MACROMETER");
    private static final Set<String> EVENT_CODES = Set.of(
            "NORMAL", "VOLTAGE_DROP", "OVERLOAD", "LAST_GASP", "TAMPER",
            "OVERVOLTAGE", "POWER_OUTAGE");
    private static final Set<String> ASSET_KINDS = Set.of(
            "PRIMARY_FUSE", "TRANSFORMER", "SERVICE_CONNECTION", "CIRCUIT_ELEMENT");
    private static final Map<String, String> REPORT_ASSET_KIND = Map.of(
            "PRIMARY_FUSE_BLOWN", "PRIMARY_FUSE",
            "DIELECTRIC_OIL_DEGRADATION", "TRANSFORMER",
            "SERVICE_CONNECTION_TAMPERING", "SERVICE_CONNECTION",
            "TRANSFORMER_OVERLOADED", "TRANSFORMER");
    private static final Pattern TIMESTAMP_SHAPE =
            Pattern.compile("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT);

    private ContractFixtureValidator() {}

    static void validateTelemetry(JsonNode envelope) {
        requireExactFields(envelope, ENVELOPE_FIELDS);
        JsonNode metadata = requireObject(envelope, "metadata");
        JsonNode payload = requireObject(envelope, "payload");
        validateMetadata(metadata, TELEMETRY_SOURCES);
        requireExactFields(payload, R12_FIELDS);

        requireIdentifier(payload, "meter_id");
        requireIdentifier(payload, "transformer_id");
        validateTimestamp(payload, "timestamp");
        requireMeasurement(payload, "voltage_rms", true);
        requireMeasurement(payload, "active_power", false);
        requireMeasurement(payload, "cumulative_kwh", true);
        requireEnum(payload, "event_code", EVENT_CODES);
    }

    static void validateFieldReport(JsonNode envelope) {
        requireExactFields(envelope, ENVELOPE_FIELDS);
        JsonNode metadata = requireObject(envelope, "metadata");
        JsonNode payload = requireObject(envelope, "payload");
        validateMetadata(metadata, Set.of("FIELD_TERMINAL"));
        requireExactFields(payload, REPORT_FIELDS);

        requireIdentifier(payload, "terminal_id");
        String assetKind = requireEnum(payload, "affected_asset_kind", ASSET_KINDS);
        requireIdentifier(payload, "affected_asset_id");
        validateTimestamp(payload, "reported_at");
        String reportKind = requireEnum(payload, "report_kind", REPORT_ASSET_KIND.keySet());
        if (!REPORT_ASSET_KIND.get(reportKind).equals(assetKind)) {
            throw violation(Reason.MISMATCHED_ASSET_KIND, "report_kind/affected_asset_kind");
        }
    }

    private static void validateMetadata(JsonNode metadata, Set<String> allowedSources) {
        requireExactFields(metadata, METADATA_FIELDS);
        requireIdentifier(metadata, "message_id");
        requireIdentifier(metadata, "run_id");
        String sourceKind = requireString(metadata, "source_kind");
        if (!allowedSources.contains(sourceKind)) {
            throw violation(Reason.SOURCE_KIND_MISMATCH, "source_kind");
        }

        JsonNode sequence = metadata.get("sequence_number");
        if (sequence == null || !sequence.isIntegralNumber() || !sequence.canConvertToLong()) {
            throw violation(Reason.WRONG_TYPE, "sequence_number");
        }
        if (sequence.longValue() <= 0) {
            throw violation(Reason.INVALID_SEQUENCE, "sequence_number");
        }
    }

    private static void validateTimestamp(JsonNode object, String field) {
        String timestamp = requireString(object, field);
        if (!TIMESTAMP_SHAPE.matcher(timestamp).matches()) {
            throw violation(Reason.INVALID_TIMESTAMP, field);
        }
        try {
            LocalDateTime.parse(timestamp, TIMESTAMP_FORMAT);
        } catch (DateTimeParseException ex) {
            throw violation(Reason.INVALID_TIMESTAMP, field);
        }
    }

    private static void requireMeasurement(JsonNode object, String field, boolean nonNegative) {
        JsonNode value = object.get(field);
        if (value == null || !value.isNumber()) {
            throw violation(Reason.WRONG_TYPE, field);
        }
        double number = value.doubleValue();
        if (!Double.isFinite(number)) {
            throw violation(Reason.NON_FINITE_MEASUREMENT, field);
        }
        if (nonNegative && number < 0.0) {
            throw violation(Reason.NEGATIVE_MEASUREMENT, field);
        }
    }

    private static String requireEnum(JsonNode object, String field, Set<String> allowed) {
        String value = requireString(object, field);
        if (!allowed.contains(value)) {
            throw violation(Reason.UNKNOWN_ENUM_VALUE, field);
        }
        return value;
    }

    private static void requireIdentifier(JsonNode object, String field) {
        String value = requireString(object, field);
        int codePointLength = value.codePointCount(0, value.length());
        if (codePointLength > 128) {
            throw violation(Reason.IDENTIFIER_TOO_LONG, field);
        }
        if (value.isBlank() || value.codePoints().anyMatch(Character::isISOControl)) {
            throw violation(Reason.EMPTY_OR_INVALID_ID, field);
        }
    }

    private static String requireString(JsonNode object, String field) {
        JsonNode value = object.get(field);
        if (value == null || !value.isTextual()) {
            throw violation(Reason.WRONG_TYPE, field);
        }
        return value.textValue();
    }

    private static JsonNode requireObject(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || !value.isObject()) {
            throw violation(Reason.WRONG_TYPE, field);
        }
        return value;
    }

    private static void requireExactFields(JsonNode object, Set<String> expected) {
        if (object == null || !object.isObject()) {
            throw violation(Reason.WRONG_TYPE, "object");
        }
        Set<String> actual = new HashSet<>();
        object.fieldNames().forEachRemaining(actual::add);
        if (!actual.containsAll(expected)) {
            throw violation(Reason.MISSING_FIELD, firstMissing(actual, expected));
        }
        if (!expected.containsAll(actual)) {
            throw violation(Reason.UNEXPECTED_FIELD, firstUnexpected(actual, expected));
        }
    }

    private static String firstMissing(Set<String> actual, Set<String> expected) {
        return expected.stream().filter(field -> !actual.contains(field)).sorted().findFirst().orElse("unknown");
    }

    private static String firstUnexpected(Set<String> actual, Set<String> expected) {
        return actual.stream().filter(field -> !expected.contains(field)).sorted().findFirst().orElse("unknown");
    }

    private static FixtureViolation violation(Reason reason, String field) {
        return new FixtureViolation(reason, field);
    }

    enum Reason {
        WRONG_TYPE,
        MISSING_FIELD,
        UNEXPECTED_FIELD,
        EMPTY_OR_INVALID_ID,
        IDENTIFIER_TOO_LONG,
        INVALID_TIMESTAMP,
        NON_FINITE_MEASUREMENT,
        NEGATIVE_MEASUREMENT,
        UNKNOWN_ENUM_VALUE,
        INVALID_SEQUENCE,
        SOURCE_KIND_MISMATCH,
        MISMATCHED_ASSET_KIND
    }

    static final class FixtureViolation extends IllegalArgumentException {
        private final Reason reason;
        private final String field;

        FixtureViolation(Reason reason, String field) {
            super(reason + ": " + field);
            this.reason = reason;
            this.field = field;
        }

        Reason reason() {
            return reason;
        }

        String field() {
            return field;
        }
    }
}
