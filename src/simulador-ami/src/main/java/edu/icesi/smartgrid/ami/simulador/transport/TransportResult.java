package edu.icesi.smartgrid.ami.simulador.transport;

import java.util.Objects;
import java.util.Optional;

/** Outcome of a single transport attempt; acknowledgement never implies persistence. */
public record TransportResult(
        String messageId,
        Outcome outcome,
        Optional<String> remoteStatus,
        Optional<String> acknowledgementStage,
        Optional<String> reasonCode,
        Optional<String> failureType,
        Optional<String> failureMessage) {
    public TransportResult {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(remoteStatus, "remoteStatus");
        Objects.requireNonNull(acknowledgementStage, "acknowledgementStage");
        Objects.requireNonNull(reasonCode, "reasonCode");
        Objects.requireNonNull(failureType, "failureType");
        Objects.requireNonNull(failureMessage, "failureMessage");
        if (messageId.isBlank()) {
            throw new IllegalArgumentException("messageId must not be blank");
        }
        if ((outcome == Outcome.ACKNOWLEDGED || outcome == Outcome.REJECTED)
                && remoteStatus.isEmpty()) {
            throw new IllegalArgumentException("a remote response outcome must retain its remote status");
        }
    }

    public static TransportResult acknowledged(
            String messageId, String remoteStatus, String acknowledgementStage, String reasonCode) {
        return response(messageId, Outcome.ACKNOWLEDGED, remoteStatus, acknowledgementStage, reasonCode);
    }

    public static TransportResult rejected(String messageId, String remoteStatus, String reasonCode) {
        return response(messageId, Outcome.REJECTED, remoteStatus, null, reasonCode);
    }

    public static TransportResult unclassifiedResponse(
            String messageId, String remoteStatus, String acknowledgementStage, String reasonCode) {
        return response(messageId, Outcome.UNCLASSIFIED_RESPONSE, remoteStatus, acknowledgementStage, reasonCode);
    }

    public static TransportResult timedOut(String messageId, String failureMessage) {
        return failure(messageId, Outcome.TIMED_OUT, "InvocationTimeout", failureMessage);
    }

    public static TransportResult connectionFailed(String messageId, String failureType, String failureMessage) {
        return failure(messageId, Outcome.CONNECTION_FAILED, failureType, failureMessage);
    }

    public static TransportResult protocolError(String messageId, String failureMessage) {
        return failure(messageId, Outcome.PROTOCOL_ERROR, "ProtocolError", failureMessage);
    }

    public static TransportResult sendFailed(String messageId, String failureType, String failureMessage) {
        return failure(messageId, Outcome.SEND_FAILED, failureType, failureMessage);
    }

    private static TransportResult response(
            String messageId, Outcome outcome, String status, String stage, String reason) {
        return new TransportResult(messageId, outcome, Optional.of(status), Optional.ofNullable(stage),
                Optional.ofNullable(reason), Optional.empty(), Optional.empty());
    }

    private static TransportResult failure(
            String messageId, Outcome outcome, String failureType, String failureMessage) {
        return new TransportResult(messageId, outcome, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.of(failureType), Optional.ofNullable(failureMessage));
    }

    public enum Outcome {
        ACKNOWLEDGED,
        REJECTED,
        UNCLASSIFIED_RESPONSE,
        TIMED_OUT,
        CONNECTION_FAILED,
        PROTOCOL_ERROR,
        SEND_FAILED
    }
}
