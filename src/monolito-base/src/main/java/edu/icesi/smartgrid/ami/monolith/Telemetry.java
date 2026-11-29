package edu.icesi.smartgrid.ami.monolith;

import java.time.LocalDateTime;
// se conserva el contador acumulado, no se calcula consumo en esta capa
public record Telemetry(String meterId, String transformerId, LocalDateTime timestamp, double voltageRms,
                        double activePower, double cumulativeKwh, String eventCode) {
    public Telemetry {
        meterId=Validation.id(meterId,"meter_id"); transformerId=Validation.id(transformerId,"transformer_id");
        timestamp=Validation.time(timestamp); voltageRms=Validation.number(voltageRms,true,"voltage_rms");
        activePower=Validation.number(activePower,false,"active_power"); cumulativeKwh=Validation.number(cumulativeKwh,true,"cumulative_kwh");
        eventCode=Validation.id(eventCode,"event_code");
    }
}
