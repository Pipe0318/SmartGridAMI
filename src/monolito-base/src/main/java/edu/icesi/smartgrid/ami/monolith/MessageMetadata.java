package edu.icesi.smartgrid.ami.monolith;

// los metadatos son internos, no cuentan como campos de r12
public record MessageMetadata(String messageId, String runId, SourceKind sourceKind, long sequenceNumber) {
    public MessageMetadata {
        messageId=Validation.id(messageId,"message_id"); runId=Validation.id(runId,"run_id");
        Validation.required(sourceKind,"source_kind"); if(sequenceNumber<=0) throw new IllegalArgumentException("secuencia invalida");
    }
}
