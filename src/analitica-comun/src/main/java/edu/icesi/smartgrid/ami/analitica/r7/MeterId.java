package edu.icesi.smartgrid.ami.analitica.r7;

public record MeterId(String value) {
    public MeterId { value = DomainValidation.token(value, "meterId"); }
}
