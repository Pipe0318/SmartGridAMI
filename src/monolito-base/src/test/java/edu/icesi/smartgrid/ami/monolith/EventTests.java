package edu.icesi.smartgrid.ami.monolith;

import java.util.Properties;
public final class EventTests {
    static void run(){var c=EventClassifier.demo();
        TestSuite.check("normal sin evento",()->TestSuite.eq(false,c.classify(DomainTests.changed("event_code","NORMAL")).event()));
        TestSuite.check("last gasp critico demo",()->{var e=c.classify(DomainTests.changed("event_code","LAST_GASP"));TestSuite.eq(1,e.priority());TestSuite.eq(OperationalState.POWER_OUTAGE,e.state());});
        TestSuite.check("tamper es sospecha",()->TestSuite.eq(OperationalState.FRAUD_SUSPECTED,c.classify(DomainTests.changed("event_code","TAMPER")).state()));
        TestSuite.check("sobrecarga",()->TestSuite.eq(OperationalState.OVERLOAD_WARNING,c.classify(DomainTests.changed("event_code","OVERLOAD")).state()));
        TestSuite.check("caida de tension no implica sobrecarga",()->TestSuite.eq(OperationalState.UNKNOWN,c.classify(DomainTests.changed("event_code","VOLTAGE_DROP")).state()));
        TestSuite.check("codigo desconocido sin prioridad inventada",()->{var e=c.classify(DomainTests.changed("event_code","OTRO"));TestSuite.eq(false,e.recognized());TestSuite.eq(null,e.priority());TestSuite.eq(OperationalState.UNKNOWN,e.state());});
        TestSuite.check("reporte parametrizado",()->TestSuite.eq("SUPPLY",c.classify(new FieldReport("F",AssetKind.PRIMARY_FUSE,"PF",Validation.time("2026-01-01 00:00:00"),"PRIMARY_FUSE_BLOWN")).category()));
        TestSuite.check("reporte tipo incompatible",()->TestSuite.reject(()->c.classify(new FieldReport("F",AssetKind.TRANSFORMER,"T",Validation.time("2026-01-01 00:00:00"),"PRIMARY_FUSE_BLOWN"))));
        TestSuite.check("reemplazo de catalogo",()->{var p=new Properties();p.setProperty("telemetry.NORMAL","NONE||NORMAL");p.setProperty("telemetry.TAMPER","SECURITY|3|FRAUD_SUSPECTED");TestSuite.eq(3,new EventClassifier(p).classify(DomainTests.changed("event_code","TAMPER")).priority());});
        TestSuite.check("catalogo sin normal falla",()->TestSuite.reject(()->new EventClassifier(new Properties())));
    }
}
