// Contrato LOCAL P4 v0.1. Requiere homologacion P1/P2/P3; no reemplaza el Slice compartido.
module ami {
module p4v1 {
    struct Metadata { string messageId; string runId; string sourceKind; long sequenceNumber; };
    struct Telemetry {
        string meterId; string transformerId; string timestamp;
        double voltageRms; double activePower; double cumulativeKwh; string eventCode;
    };
    struct FieldReport {
        string terminalId; string affectedAssetKind; string affectedAssetId;
        string reportedAt; string reportKind;
    };
    struct Receipt { string messageId; string status; string acknowledgementLevel; string reasonCode; };
    struct Task { bool present; string id; string run; string kind; string payload; string token; int attempts; };
    interface WorkCoordinator {
        Task claim(string queue);
        bool renew(Task task);
        bool complete(Task task, string result, bool notify);
        void fail(Task task, bool permanent, string code);
    };
    interface Ingestion {
        Receipt receiveTelemetry(Telemetry payload, Metadata metadata);
        Receipt receiveFieldReport(FieldReport payload, Metadata metadata);
        // JSON propio P4: runId, year, dataVersion, topologyVersion, policyVersion,
        // normalizationVersion, reportingZone, analyticsJarSha256.
        Receipt scheduleAnnual(string requestJson);
    };
};
};
