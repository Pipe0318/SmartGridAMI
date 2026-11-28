package edu.icesi.smartgrid.ami.analitica.r7;

public record CircuitId(String value) {
    public CircuitId { value = DomainValidation.token(value, "circuitId"); }
}
