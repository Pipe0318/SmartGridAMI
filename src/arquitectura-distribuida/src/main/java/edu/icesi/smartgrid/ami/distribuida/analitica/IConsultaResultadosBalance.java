package edu.icesi.smartgrid.ami.distribuida.analitica;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Interfaz provista por C9 y consumida por el cliente web (HTTPS/REST). */
public interface IConsultaResultadosBalance {
    /**
     * @param nivel "transformador" o "circuito"
     * @param filtros mes (YYYY-MM), circuito, transformador, clasificacion; vacios = sin filtro
     */
    List<Map<String, String>> balances(String nivel, Map<String, String> filtros) throws IOException;
}
