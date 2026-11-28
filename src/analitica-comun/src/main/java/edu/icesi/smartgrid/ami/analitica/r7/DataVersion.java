package edu.icesi.smartgrid.ami.analitica.r7;

public record DataVersion(String value) {
    public DataVersion { value = DomainValidation.token(value, "dataVersion"); }
}
