package edu.icesi.smartgrid.ami.analitica.r7;

public record TopologyVersion(String value) {
    public TopologyVersion { value = DomainValidation.token(value, "topologyVersion"); }
}
