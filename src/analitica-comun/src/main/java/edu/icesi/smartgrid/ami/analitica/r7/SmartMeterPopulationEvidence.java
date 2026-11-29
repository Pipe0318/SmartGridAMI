package edu.icesi.smartgrid.ami.analitica.r7;

/** Evidencia explícita para distinguir inventario realmente vacío de inventario incompleto. */
public enum SmartMeterPopulationEvidence {
    NOT_APPLICABLE,
    UNCONFIRMED,
    CONFIRMED_EMPTY
}
