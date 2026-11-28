package edu.icesi.smartgrid.ami.analitica.r7;

public record TransformerId(String value) {
    public TransformerId { value = DomainValidation.token(value, "transformerId"); }
}
