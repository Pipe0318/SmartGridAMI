// Proposal P2-CONTRACT-01 v0.1. Not approved for production integration.
// Compile in isolation; this is not part of the module's productive Slice sources.
module ami {
    module p2contractproposalv1 {
        enum TelemetryEventCode {
            Normal,
            VoltageDrop,
            Overload,
            LastGasp,
            Tamper,
            Overvoltage,
            PowerOutage
        };

        enum SourceKind {
            SmartMeter,
            MacroMeter,
            FieldTerminal
        };

        enum FieldReportKind {
            PrimaryFuseBlown,
            DielectricOilDegradation,
            ServiceConnectionTampering,
            TransformerOverloaded
        };

        enum AffectedAssetKind {
            PrimaryFuse,
            Transformer,
            ServiceConnection,
            CircuitElement
        };

        enum ReceiptStatus {
            Accepted,
            Duplicate,
            Rejected,
            RetryableFailure
        };

        enum AcknowledgementLevel {
            None,
            Received,
            Validated,
            Enqueued,
            Persisted
        };

        // The seven required R12 fields only. Metadata is carried by the envelope.
        struct R12Telemetry {
            string meterId;
            string transformerId;
            string timestamp;
            double voltageRms;
            double activePower;
            double cumulativeKwh;
            TelemetryEventCode eventCode;
        };

        struct MessageMetadata {
            string messageId;
            string runId;
            SourceKind sourceKind;
            long sequenceNumber;
        };

        struct TelemetryEnvelope {
            R12Telemetry payload;
            MessageMetadata metadata;
        };

        // Reports are a separate logical channel and do not contain R12 readings.
        struct FieldReport {
            string terminalId;
            AffectedAssetKind affectedAssetKind;
            string affectedAssetId;
            string reportedAt;
            FieldReportKind reportKind;
        };

        struct FieldReportEnvelope {
            FieldReport payload;
            MessageMetadata metadata;
        };

        struct IngestionReceipt {
            string messageId;
            ReceiptStatus status;
            AcknowledgementLevel acknowledgementLevel;
            string reasonCode;
        };

        // These operations are a proposed synchronous (twoway) candidate.
        // The functional names do not dictate Ice invocation mode or transport.
        interface IRecepcionDatagramas {
            IngestionReceipt receiveTelemetry(TelemetryEnvelope message);
        };

        interface IIngresoReportesCampo {
            IngestionReceipt receiveFieldReport(FieldReportEnvelope report);
        };
    };
};
