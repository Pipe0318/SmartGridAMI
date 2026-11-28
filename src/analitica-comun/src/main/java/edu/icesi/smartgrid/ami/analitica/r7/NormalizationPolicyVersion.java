package edu.icesi.smartgrid.ami.analitica.r7;

public record NormalizationPolicyVersion(String value) {
    public NormalizationPolicyVersion { value = DomainValidation.token(value, "normalizationPolicyVersion"); }
}
