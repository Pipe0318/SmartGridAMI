package edu.icesi.smartgrid.ami.analitica.r7;

public record R7PolicyVersion(String value) {
    public R7PolicyVersion { value = DomainValidation.token(value, "policyVersion"); }
}
