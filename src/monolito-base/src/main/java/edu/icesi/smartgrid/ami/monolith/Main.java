package edu.icesi.smartgrid.ami.monolith;

import java.nio.file.Files;
import java.util.Map;
public final class Main {
    private Main() {}
    public static void main(String[] args) {
        var config=AppConfig.from(System.getenv());
        System.out.println("Smart Grid AMI | monolito base | Java " + Runtime.version().feature());
        System.out.println("directorio de datos: " + config.dataDirectory());
        if(args.length==0||(args.length==1&&args[0].equals("--check"))){System.out.println("arranque local correcto; receptor de red pendiente");return;}
        if(args.length!=1||!args[0].equals("--demo"))throw new IllegalArgumentException("uso: --check o --demo");
        try{
            Files.createDirectories(config.dataDirectory());
            String path=config.dataDirectory().resolve("grid-demo").toString().replace('\\','/');
            try(var db=new JdbcStore("jdbc:hsqldb:file:"+path,"SA","")){
                db.register(new Topology.Circuit("C-DEMO","Z-DEMO"));db.register(new Topology.Transformer("T-DEMO","C-DEMO"));db.register(new Topology.Device("SM-DEMO","T-DEMO",SourceKind.SMART_METER));
                var service=new IngestionService(db,EventClassifier.demo());
                var fields=Map.of("meter_id","SM-DEMO","transformer_id","T-DEMO","timestamp","2026-01-01 09:00:00","voltage_rms","120","active_power","2","cumulative_kwh","100","event_code","OVERLOAD");
                System.out.println("acuse local: "+service.receiveTelemetry(fields,new MessageMetadata("demo-1","demo",SourceKind.SMART_METER,1)));
                System.out.println("estado del circuito demo: "+db.circuitState("C-DEMO"));System.out.println("lecturas persistidas: "+db.readingCount());
            }
        }catch(Exception e){throw new IllegalStateException("fallo de demo local",e);}
    }
}
