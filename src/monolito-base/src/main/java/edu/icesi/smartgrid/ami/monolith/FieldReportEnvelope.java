package edu.icesi.smartgrid.ami.monolith;

public record FieldReportEnvelope(FieldReport payload, MessageMetadata metadata) {
    public FieldReportEnvelope {
        Validation.required(payload,"payload"); Validation.required(metadata,"metadata");
        if(metadata.sourceKind()!=SourceKind.FIELD_TERMINAL) throw new IllegalArgumentException("fuente de reporte invalida");
    }
}
