package edu.icesi.smartgrid.ami.monolith;

public enum OperationalState {
    UNKNOWN(1), NORMAL(0), OVERLOAD_WARNING(2), FRAUD_SUSPECTED(3), POWER_OUTAGE(4);
    private final int demoRank;
    OperationalState(int demoRank){this.demoRank=demoRank;}
    // precedencia de demostracion; no es una regla oficial de la empresa
    public int demoRank(){return demoRank;}
}
