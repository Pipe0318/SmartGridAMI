package edu.icesi.smartgrid.ami.monolith;

import java.util.Map;
public final class BootstrapTests {
    static void run() {
        TestSuite.check("config por defecto", () -> TestSuite.eq("data", AppConfig.from(Map.of()).dataDirectory().getFileName().toString()));
        TestSuite.check("config externa", () -> TestSuite.eq("piloto", AppConfig.from(Map.of("AMI_DATA_DIR","piloto")).dataDirectory().getFileName().toString()));
        TestSuite.check("directorio vacio", () -> TestSuite.reject(() -> AppConfig.from(Map.of("AMI_DATA_DIR"," "))));
        TestSuite.check("arranque", () -> Main.main(new String[]{"--check"}));
    }
}
