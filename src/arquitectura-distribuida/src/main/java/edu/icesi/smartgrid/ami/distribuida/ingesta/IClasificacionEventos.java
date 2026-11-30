package edu.icesi.smartgrid.ami.distribuida.ingesta;

import edu.icesi.smartgrid.ami.comun.CatalogoEventos;
import edu.icesi.smartgrid.ami.comun.LecturaR12;
import edu.icesi.smartgrid.ami.comun.RepositorioAmi;
import edu.icesi.smartgrid.ami.contratos.Acuse;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.util.Map;

/** Interfaz provista por C3 y requerida por C1. */
public interface IClasificacionEventos {
    CatalogoEventos.Clasificacion clasificar(LecturaR12 lectura);

    /** Clasifica un reporte de cuadrilla segun el menu parametrizado y lo registra. */
    Acuse registrarReporte(RepositorioAmi.Reporte reporte) throws ServicioNoDisponible;

    /** Menu parametrizado que muestra la aplicacion de campo. */
    Map<String, CatalogoEventos.Regla> menuCampo();
}
