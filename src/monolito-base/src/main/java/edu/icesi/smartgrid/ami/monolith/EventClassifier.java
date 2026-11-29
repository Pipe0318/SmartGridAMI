package edu.icesi.smartgrid.ami.monolith;

import java.io.*;
import java.util.*;
// las reglas se cargan desde configuracion y pueden reemplazarse al acordar c3
public final class EventClassifier {
    private record Rule(Classification classification, AssetKind assetKind) {}
    private final Map<String,Rule> telemetry, field;
    public EventClassifier(Properties properties) {
        var t=new HashMap<String,Rule>();var f=new HashMap<String,Rule>();
        for(String key:properties.stringPropertyNames()) {
            String[] k=key.split("\\.",2); if(k.length!=2 || !(k[0].equals("telemetry") || k[0].equals("field"))) throw new IllegalArgumentException("regla invalida: "+key);
            Validation.id(k[1],"codigo");String[] v=properties.getProperty(key).split("\\|",-1);boolean isField=k[0].equals("field");
            if(v.length!=(isField?4:3))throw new IllegalArgumentException("regla incompleta: "+key);
            OperationalState state=OperationalState.valueOf(v[2]);
            boolean event=!v[0].equals("NONE");
            if(!event && (!v[1].isEmpty() || isField || state!=OperationalState.NORMAL))throw new IllegalArgumentException("regla sin alarma invalida");
            Integer priority=event?Integer.valueOf(v[1]):null;
            var rule=new Rule(new Classification(event,event?v[0]:null,priority,state,true),isField?AssetKind.valueOf(v[3]):null);
            (isField?f:t).put(k[1],rule);
        }
        if(!t.containsKey("NORMAL") || t.get("NORMAL").classification().event())throw new IllegalArgumentException("falta regla NORMAL");
        telemetry=Map.copyOf(t);field=Map.copyOf(f);
    }
    public static EventClassifier demo() {
        try(var input=EventClassifier.class.getResourceAsStream("/events-demo.properties")) {
            if(input==null)throw new IllegalStateException("falta catalogo demo");var p=new Properties();p.load(input);return new EventClassifier(p);
        } catch(IOException e){throw new UncheckedIOException(e);}
    }
    private Classification unknown(){return new Classification(true,"UNCLASSIFIED",null,OperationalState.UNKNOWN,false);}
    public Classification classify(Telemetry reading){var rule=telemetry.get(reading.eventCode());return rule==null?unknown():rule.classification();}
    public Classification classify(FieldReport report){var rule=field.get(report.reportKind());if(rule==null)return unknown();if(rule.assetKind()!=report.affectedAssetKind())throw new IllegalArgumentException("tipo de activo incompatible con reporte");return rule.classification();}
}
