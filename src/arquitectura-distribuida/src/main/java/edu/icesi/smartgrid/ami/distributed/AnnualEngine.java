package edu.icesi.smartgrid.ami.distributed;

import java.util.List;

/** Adaptador local a la MISMA biblioteca R7 de P2. Ninguna formula pertenece al broker. */
public interface AnnualEngine {
    List<String> circuits(String requestJson) throws Exception;
    String calculate(String requestJson, String circuitId) throws Exception;

    static AnnualEngine load() {
        String name = Config.env("AMI_ANNUAL_ENGINE", "");
        if (name.isBlank()) return null;
        try { return (AnnualEngine) Class.forName(name).getConstructor().newInstance(); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Adaptador R7 no disponible", e); }
    }
}
