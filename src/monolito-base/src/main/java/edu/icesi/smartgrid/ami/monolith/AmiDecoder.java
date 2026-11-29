package edu.icesi.smartgrid.ami.monolith;

import java.util.Map;
import java.util.Set;
// adaptador interno de campos; el contrato de transporte ice sigue pendiente
public final class AmiDecoder {
    private static final Set<String> FIELDS=Set.of("meter_id","transformer_id","timestamp","voltage_rms","active_power","cumulative_kwh","event_code");
    public Telemetry decode(Map<String,String> values) {
        if(values==null || !values.keySet().equals(FIELDS) || values.values().stream().anyMatch(java.util.Objects::isNull)) throw new IllegalArgumentException("se requieren los siete campos r12");
        return new Telemetry(values.get("meter_id"),values.get("transformer_id"),Validation.time(values.get("timestamp")),
            parse(values.get("voltage_rms")),parse(values.get("active_power")),parse(values.get("cumulative_kwh")),values.get("event_code"));
    }
    private double parse(String text) {
        if(!text.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")) throw new IllegalArgumentException("numero invalido");
        return Double.parseDouble(text);
    }
}
