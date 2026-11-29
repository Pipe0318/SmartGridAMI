package edu.icesi.smartgrid.ami.distributed.r7;

import com.fasterxml.jackson.databind.JsonNode;
import edu.icesi.smartgrid.ami.analitica.r7.*;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;

/**
 * Adaptador P4 de consulta al historico/topologia preparados por P2.
 * Implementar cuando exista esquema/diccionario. No escoger semantica CSV por conjetura.
 * El proveedor debe ser thread-safe, fijar versiones y normalizar mediante context.normalize(...).
 */
public interface HistoricalSource {
    /** Inventario completo del alcance acordado; no omitir circuitos sin lecturas. */
    List<String> circuits(JsonNode request) throws Exception;
    /** Topologia completa del circuito, incluidas asociaciones temporales y entidades sin datos. */
    R7ProcessingContext context(JsonNode request, String circuitId) throws Exception;
    /** Solo el mes actual, con evidencia normalizadora autentica. Lista vacia expresa faltantes. */
    Collection<NormalizationResult> month(R7ProcessingContext context, YearMonth month) throws Exception;
}
