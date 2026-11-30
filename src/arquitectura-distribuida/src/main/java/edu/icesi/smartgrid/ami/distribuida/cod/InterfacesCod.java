package edu.icesi.smartgrid.ami.distribuida.cod;

import com.fasterxml.jackson.databind.JsonNode;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/*
 * Interfaces del servidor de aplicaciones COD (N7), con los mismos nombres del diagrama de
 * despliegue. Hacia otros nodos, IConsultaTopologia e IValidacionSesion salen por HTTPS/REST;
 * IConsultaUltimoEstado e IConsultaEstadoEventos son Ice (SmartGrid.ice).
 */

record Credencial(String usuario, String nombre, String rol, String alcance, String sal, String hash, boolean activo) { }

// ---------------------------------------------------------------- C10

interface IGestionUsuariosRoles {
    List<Map<String, Object>> usuarios(String token) throws SQLException;

    void guardarUsuario(String token, String usuario, String nombre, String rol, String alcance, String clave)
            throws SQLException;

    void desactivarUsuario(String token, String usuario) throws SQLException;

    Map<String, List<String>> roles(String token) throws SQLException;

    void definirPermisos(String token, String rol, List<String> permisos) throws SQLException;
}

interface IConsultaPermisos {
    boolean tienePermiso(String rol, String permiso) throws SQLException;

    List<String> permisosDe(String rol) throws SQLException;
}

interface IConsultaCredenciales {
    Optional<Credencial> credencialDe(String usuario) throws SQLException;
}

// ---------------------------------------------------------------- C11

interface IAutenticacionSesiones {
    /** @return token firmado y datos del usuario */
    Map<String, Object> iniciarSesion(String usuario, String clave) throws SQLException;

    void cerrarSesion(String token) throws SQLException;
}

/** IValidacionSesion en proceso (hacia otros nodos C11 la expone como GET /api/auth/yo). */
interface IValidacionSesionLocal {
    TokenSesion validarSesion(String token) throws SQLException;
}

// ---------------------------------------------------------------- C5

interface IAsignacionZonasCircuitos {
    void asignar(String token, String operador, String tipo, String valor) throws SQLException;

    void retirar(String token, String operador, String tipo, String valor) throws SQLException;
}

interface IConsultaAsignaciones {
    List<Map<String, Object>> asignaciones(String operador) throws SQLException;

    /** Transformadores que puede supervisar la sesion (todos si el rol lo permite). */
    Set<String> transformadoresVisibles(TokenSesion sesion) throws SQLException;
}

// ---------------------------------------------------------------- C6

interface IConsultaTopologiaLocal {
    TopologiaRed red();
}

interface IConsultaJerarquiaRed {
    /** circuito -> transformadores visibles, con sus medidores */
    List<Map<String, Object>> jerarquia(TokenSesion sesion) throws SQLException;
}

// ---------------------------------------------------------------- C7

/** Lo que llega desde C4 por el servidor de mensajeria. */
interface IEventosEstadoPersistido {
    void alPersistirEstado(JsonNode notificacion);
}

interface IMapaEstadoRed {
    Map<String, Object> mapa(Set<String> visibles);
}

interface IVisualizacionZonasOperador {
    Map<String, Object> detalleTransformador(TokenSesion sesion, String transformadorId) throws SQLException;
}

/** Observer: C7 es el sujeto y cada cliente conectado un observador. */
interface IActualizacionesMapa {
    void suscribir(ObservadorRed observador);

    void retirar(ObservadorRed observador);
}

interface ObservadorRed {
    boolean interesadoEn(String transformadorId);

    void notificar(String mensaje);
}
