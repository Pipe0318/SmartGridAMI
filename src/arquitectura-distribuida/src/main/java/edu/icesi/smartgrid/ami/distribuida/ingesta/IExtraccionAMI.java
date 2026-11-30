package edu.icesi.smartgrid.ami.distribuida.ingesta;

import edu.icesi.smartgrid.ami.comun.LecturaR12;
import edu.icesi.smartgrid.ami.contratos.Acuse;
import edu.icesi.smartgrid.ami.contratos.RegistroLectura;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Interfaz provista por C2 y requerida por C1. */
public interface IExtraccionAMI {
    /** Extrae los campos R12 de la trama; lanza IllegalArgumentException si viene mal. */
    LecturaR12 extraer(String trama);

    /** Persiste en C4 lecturas decodificadas; la respuesta llega despues del commit. */
    CompletableFuture<Acuse[]> almacenar(List<RegistroLectura> lecturas);
}
