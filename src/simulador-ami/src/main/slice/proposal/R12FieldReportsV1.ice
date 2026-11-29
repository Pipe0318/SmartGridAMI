// P2-CONTRACT-01 v0.1 — provisional Persona 2 client contract; not approved by P1/P3/P4.
module ami {
    module p2contractproposalv1 {
        enum TelemetryEventCode { Normal, VoltageDrop, Overload, LastGasp, Tamper, Overvoltage, PowerOutage };
        enum SourceKind { SmartMeter, MacroMeter, FieldTerminal };
        enum FieldReportKind { PrimaryFuseBlown, DielectricOilDegradation, ServiceConnectionTampering, TransformerOverloaded };
        enum AffectedAssetKind { PrimaryFuse, Transformer, ServiceConnection, CircuitElement };
        enum ReceiptStatus { Accepted, Duplicate, Rejected, RetryableFailure };
        enum AcknowledgementLevel { None, Received, Validated, Enqueued, Persisted };

        // The seven logical R12 fields. Transport metadata stays outside the payload.
        struct R12Telemetry {
            string meterId;
            string transformerId;
            string timestamp;
            double voltageRms;
            double activePower;
            double cumulativeKwh;
            TelemetryEventCode eventCode;
        };
        struct MessageMetadata { string messageId; string runId; SourceKind sourceKind; long sequenceNumber; };
        struct TelemetryEnvelope { R12Telemetry payload; MessageMetadata metadata; };
        struct FieldReport {
            string terminalId;
            AffectedAssetKind affectedAssetKind;
            string affectedAssetId;
            string reportedAt;
            FieldReportKind reportKind;
        };
        struct FieldReportEnvelope { FieldReport payload; MessageMetadata metadata; };
        struct IngestionReceipt {
            string messageId;
            ReceiptStatus status;
            AcknowledgementLevel acknowledgementLevel;
            string reasonCode;
        };
        interface IRecepcionDatagramas { IngestionReceipt receiveTelemetry(TelemetryEnvelope message); };
        interface IIngresoReportesCampo { IngestionReceipt receiveFieldReport(FieldReportEnvelope report); };
    };
};
