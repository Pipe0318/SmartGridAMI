package edu.icesi.smartgrid.ami.analitica.r7;

/** Explicit source unit; no unit is inferred from the numeric magnitude. */
public enum EnergySourceUnit {
    KILOWATT_HOUR,
    WATT_HOUR,
    KILOWATT,
    WATT;

    public boolean isEnergyUnit() {
        return this == KILOWATT_HOUR || this == WATT_HOUR;
    }

    public boolean isPowerUnit() {
        return this == KILOWATT || this == WATT;
    }
}
