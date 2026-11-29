package edu.icesi.smartgrid.ami.monolith;

public record Receipt(String messageId, Status status) {
    public enum Status { PERSISTED, DUPLICATE, CONFLICT, REJECTED }
}
