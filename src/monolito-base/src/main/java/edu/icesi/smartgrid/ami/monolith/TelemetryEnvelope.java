package edu.icesi.smartgrid.ami.monolith;

public record TelemetryEnvelope(Telemetry payload, MessageMetadata metadata) {
    public TelemetryEnvelope {
        Validation.required(payload,"payload"); Validation.required(metadata,"metadata");
        if(metadata.sourceKind()==SourceKind.FIELD_TERMINAL) throw new IllegalArgumentException("fuente de telemetria invalida");
    }
}
