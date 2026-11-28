package edu.icesi.smartgrid.ami.analitica.r7;

public record AssociationId(String value) {
    public AssociationId { value = DomainValidation.token(value, "associationId"); }
}
