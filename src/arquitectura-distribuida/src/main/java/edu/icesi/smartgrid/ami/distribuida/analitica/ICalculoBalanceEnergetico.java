package edu.icesi.smartgrid.ami.distribuida.analitica;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/** Interfaz provista por C8 y requerida por C9. */
public interface ICalculoBalanceEnergetico {
    /** Lanza el calculo del anio en el cluster y devuelve el identificador de la corrida. */
    String iniciarCalculo(int anio) throws Exception;

    /** Estado de la corrida actual o de la ultima: particiones hechas, workers, tiempos. */
    Map<String, Object> estadoCalculo();

    /** Carpeta con los resultados de la ultima corrida terminada. */
    Optional<Path> ultimosResultados();
}
