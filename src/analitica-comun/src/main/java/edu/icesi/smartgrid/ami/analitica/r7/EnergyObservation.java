package edu.icesi.smartgrid.ami.analitica.r7;

/** Parsed source-neutral measurement. It never represents a CSV row layout. */
public sealed interface EnergyObservation
        permits CumulativeReading, IntervalEnergy, PowerInterval, PowerSample, MonthlyAggregate {
    MeterId deviceId();
    String sourceRecordId();
    EnergySourceUnit unit();
}
