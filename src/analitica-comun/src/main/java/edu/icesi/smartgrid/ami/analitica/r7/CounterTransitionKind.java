package edu.icesi.smartgrid.ami.analitica.r7;

/** Evidence attached to a cumulative reading about its transition from the prior reading. */
public enum CounterTransitionKind {
    FIRST,
    CONTINUOUS,
    UNKNOWN,
    RESET,
    ROLLOVER
}
