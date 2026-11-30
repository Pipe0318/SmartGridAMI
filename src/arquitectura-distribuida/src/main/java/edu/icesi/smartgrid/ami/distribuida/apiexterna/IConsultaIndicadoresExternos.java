package edu.icesi.smartgrid.ami.distribuida.apiexterna;

import java.util.List;
import java.util.Map;

/** Interfaz provista por C13 y requerida por C12. */
public interface IConsultaIndicadoresExternos {
    /** Calidad y continuidad por zona y mes. zona vacia = todas. */
    List<Map<String, Object>> indicadores(String zona, String mes) throws Exception;

    Map<String, Object> historialConsumo(String medidorId) throws Exception;
}
