package edu.icesi.smartgrid.ami.monolith;

import java.util.*;
public final class DomainTests {
    static Map<String,String> valid() {return new HashMap<>(Map.of("meter_id","SM-01","transformer_id","T-01","timestamp","2026-02-28 14:10:00","voltage_rms","120.5","active_power","-2.5","cumulative_kwh","1200","event_code","NORMAL"));}
    static Telemetry changed(String field,String value) {var m=valid();m.put(field,value);return new AmiDecoder().decode(m);}
    static void run() {
        TestSuite.check("r12 siete campos y potencia firmada", () -> {var r=new AmiDecoder().decode(valid());TestSuite.eq("SM-01",r.meterId());TestSuite.eq(-2.5,r.activePower());TestSuite.eq(1200.0,r.cumulativeKwh());});
        TestSuite.check("fecha imposible", () -> TestSuite.reject(() -> changed("timestamp","2026-02-30 00:00:00")));
        TestSuite.check("fecha con offset no permitido", () -> TestSuite.reject(() -> changed("timestamp","2026-02-28 00:00:00Z")));
        TestSuite.check("nan", () -> TestSuite.reject(() -> changed("voltage_rms","NaN")));
        TestSuite.check("infinito", () -> TestSuite.reject(() -> changed("active_power","1e999")));
        TestSuite.check("voltaje negativo", () -> TestSuite.reject(() -> changed("voltage_rms","-1")));
        TestSuite.check("contador negativo", () -> TestSuite.reject(() -> changed("cumulative_kwh","-1")));
        TestSuite.check("id vacio", () -> TestSuite.reject(() -> changed("meter_id"," ")));
        TestSuite.check("campo ausente", () -> TestSuite.reject(() -> {var m=valid();m.remove("event_code");new AmiDecoder().decode(m);}));
        TestSuite.check("campo adicional no es r12", () -> TestSuite.reject(() -> {var m=valid();m.put("otro","1");new AmiDecoder().decode(m);}));
        TestSuite.check("codigo no homologado se conserva", () -> TestSuite.eq("FUTURE_CODE",changed("event_code","FUTURE_CODE").eventCode()));
        TestSuite.check("secuencia no positiva", () -> TestSuite.reject(() -> new MessageMetadata("m","r",SourceKind.SMART_METER,0)));
        TestSuite.check("fuente incompatible", () -> TestSuite.reject(() -> new TelemetryEnvelope(new AmiDecoder().decode(valid()),new MessageMetadata("m","r",SourceKind.FIELD_TERMINAL,1))));
        TestSuite.check("reporte sin r12", () -> {var r=new FieldReport("F-01",AssetKind.TRANSFORMER,"T-01",Validation.time("2026-02-28 14:10:00"),"TRANSFORMER_OVERLOADED");new FieldReportEnvelope(r,new MessageMetadata("m","r",SourceKind.FIELD_TERMINAL,1));});
        TestSuite.check("terminal no se registra como medidor", () -> TestSuite.reject(() -> new Topology.Device("F-01","T-01",SourceKind.FIELD_TERMINAL)));
    }
}
