package edu.icesi.smartgrid.ami.analitica.r7;

/** Two readings at an exact instant delimit a reset without inventing energy. */
public enum CounterReadingPhase {
    REGULAR,
    BEFORE_RESET,
    AFTER_RESET
}
