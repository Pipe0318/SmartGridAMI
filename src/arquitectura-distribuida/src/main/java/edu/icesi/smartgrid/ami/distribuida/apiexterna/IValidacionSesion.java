package edu.icesi.smartgrid.ami.distribuida.apiexterna;

import edu.icesi.smartgrid.ami.comun.TokenSesion;

/** Interfaz que C12 requiere de C11 (HTTPS/REST hacia el servidor COD). */
public interface IValidacionSesion {
    /** @throws SecurityException si el token no corresponde a una sesion vigente */
    TokenSesion validar(String token) throws Exception;
}
