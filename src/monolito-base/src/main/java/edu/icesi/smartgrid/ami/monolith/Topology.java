package edu.icesi.smartgrid.ami.monolith;

public final class Topology {
    private Topology() {}
    public record Circuit(String id, String zone) {
        public Circuit { id=Validation.id(id,"circuit_id");zone=Validation.id(zone,"zone"); }
    }
    public record Transformer(String id, String circuitId) {
        public Transformer { id=Validation.id(id,"transformer_id");circuitId=Validation.id(circuitId,"circuit_id"); }
    }
    public record Device(String id, String transformerId, SourceKind kind) {
        public Device { id=Validation.id(id,"device_id");transformerId=Validation.id(transformerId,"transformer_id");Validation.required(kind,"kind");if(kind==SourceKind.FIELD_TERMINAL)throw new IllegalArgumentException("terminal no es medidor"); }
    }
}
