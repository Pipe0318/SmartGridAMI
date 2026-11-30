package edu.icesi.smartgrid.ami.simulador.transport;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.Emission;
import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner.SourceKind;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;

/** Immutable local message with stable correlation and per-device sequence metadata. */
public record TransportEnvelope(
        String runId,
        String messageId,
        SourceKind sourceKind,
        EntityId deviceId,
        long sequenceNumber,
        Object payload) {
    public TransportEnvelope {
        requireText(runId, "runId");
        requireText(messageId, "messageId");
        Objects.requireNonNull(sourceKind, "sourceKind");
        Objects.requireNonNull(deviceId, "deviceId");
        Objects.requireNonNull(payload, "payload");
        if (sequenceNumber < 1) {
            throw new IllegalArgumentException("sequenceNumber must be positive");
        }
        boolean validPayload = switch (sourceKind) {
            case SMART_METER, MACRO_METER -> payload instanceof TelemetryReading reading
                    && reading.meterId().equals(deviceId);
            case FIELD_TERMINAL -> payload instanceof FieldReport report
                    && report.terminalId().equals(deviceId);
        };
        if (!validPayload) {
            throw new IllegalArgumentException("payload type or identity does not match sourceKind/deviceId");
        }
    }

    /** Uses a one-based wire sequence while preserving the zero-based runner ordinal. */
    public static TransportEnvelope fromEmission(String runId, Emission emission) {
        Objects.requireNonNull(emission, "emission");
        long sequenceNumber = Math.addExact(emission.ordinal(), 1L);
        String messageId = messageId(runId, emission.sourceKind(), emission.deviceId(), sequenceNumber);
        return new TransportEnvelope(
                runId, messageId, emission.sourceKind(), emission.deviceId(), sequenceNumber, emission.payload());
    }

    private static String messageId(String runId, SourceKind sourceKind, EntityId deviceId, long sequenceNumber) {
        requireText(runId, "runId");
        String encodedRun = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(runId.getBytes(StandardCharsets.UTF_8));
        String encodedDevice = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(deviceId.value().getBytes(StandardCharsets.UTF_8));
        return "p2-local:" + encodedRun + ':' + sourceKind.name() + ':' + encodedDevice + ':' + sequenceNumber;
    }

    private static void requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(name + " must be non-blank and contain no control characters");
        }
    }
}
