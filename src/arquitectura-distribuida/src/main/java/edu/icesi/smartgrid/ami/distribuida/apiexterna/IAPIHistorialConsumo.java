package edu.icesi.smartgrid.ami.distribuida.apiexterna;

import edu.icesi.smartgrid.ami.comun.ServidorHttp.Peticion;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;

/** Provista por C12: GET /api/externa/v1/consumo/{medidor}. */
public interface IAPIHistorialConsumo {
    Respuesta historialConsumo(Peticion peticion) throws Exception;
}
