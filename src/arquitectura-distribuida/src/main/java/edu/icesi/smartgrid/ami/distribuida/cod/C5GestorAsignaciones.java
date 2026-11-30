package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.BaseDatos;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.Sql;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

/** C5. Gestor de asignaciones (R8): que zonas y circuitos supervisa cada operador. */
public final class C5GestorAsignaciones implements IAsignacionZonasCircuitos, IConsultaAsignaciones {
    private final BaseDatos base;
    private final IConsultaTopologiaLocal topologia;   // C6
    private final IConsultaPermisos permisos;          // C10
    private final IValidacionSesionLocal sesiones;     // C11

    public C5GestorAsignaciones(BaseDatos base, IConsultaTopologiaLocal topologia, IConsultaPermisos permisos,
            IValidacionSesionLocal sesiones) {
        this.base = base;
        this.topologia = topologia;
        this.permisos = permisos;
        this.sesiones = sesiones;
    }

    private void exigirGestion(String token) throws SQLException {
        var s = sesiones.validarSesion(token);
        if (!permisos.tienePermiso(s.rol(), "asignaciones.gestionar"))
            throw new ServidorHttp.Prohibido("Se requiere permiso para asignar zonas y circuitos");
    }

    private void validar(String tipo, String valor) {
        var red = topologia.red();
        boolean existe = switch (String.valueOf(tipo)) {
            case "ZONA" -> red.circuitos().stream().anyMatch(c -> c.zona().equals(valor));
            case "CIRCUITO" -> red.circuitos().stream().anyMatch(c -> c.id().equals(valor));
            default -> throw new IllegalArgumentException("El tipo debe ser ZONA o CIRCUITO");
        };
        if (!existe) throw new IllegalArgumentException("No existe " + tipo.toLowerCase() + " " + valor);
    }

    @Override
    public void asignar(String token, String operador, String tipo, String valor) throws SQLException {
        exigirGestion(token);
        validar(tipo, valor);
        try (var db = base.abrir()) {
            var rol = Sql.consultar(db, "SELECT rol FROM rel.usuarios WHERE usuario=? AND activo", r -> r.getString(1), operador);
            if (rol.isEmpty() || !rol.getFirst().equals("OPERADOR"))
                throw new IllegalArgumentException("Solo se asigna a ingenieros operadores activos");
            Sql.ejecutar(db, "INSERT INTO rel.asignaciones VALUES (?,?,?) ON CONFLICT DO NOTHING", operador, tipo, valor);
        }
    }

    /** Carga inicial, sin sesion. */
    void sembrar(String operador, String tipo, String valor) throws SQLException {
        validar(tipo, valor);
        try (var db = base.abrir()) {
            Sql.ejecutar(db, "INSERT INTO rel.asignaciones VALUES (?,?,?) ON CONFLICT DO NOTHING", operador, tipo, valor);
        }
    }

    @Override
    public void retirar(String token, String operador, String tipo, String valor) throws SQLException {
        exigirGestion(token);
        try (var db = base.abrir()) {
            if (Sql.ejecutar(db, "DELETE FROM rel.asignaciones WHERE operador=? AND tipo=? AND valor=?", operador, tipo, valor) == 0)
                throw new NoSuchElementException("Esa asignacion no existe");
        }
    }

    @Override
    public List<Map<String, Object>> asignaciones(String operador) throws SQLException {
        try (var db = base.abrir()) {
            return Sql.mapas(db, "SELECT operador,tipo,valor FROM rel.asignaciones WHERE (? = '' OR operador = ?) "
                    + "ORDER BY operador,tipo,valor", operador, operador);
        }
    }

    @Override
    public Set<String> transformadoresVisibles(TokenSesion sesion) throws SQLException {
        TopologiaRed red = topologia.red();
        if (permisos.tienePermiso(sesion.rol(), "mapa.todo"))
            return red.transformadores().stream().map(TopologiaRed.Transformador::id).collect(Collectors.toSet());
        if (!permisos.tienePermiso(sesion.rol(), "mapa.ver"))
            throw new ServidorHttp.Prohibido("El rol " + sesion.rol() + " no supervisa la red");
        var zonas = new HashSet<String>();
        var circuitos = new HashSet<String>();
        for (var a : asignaciones(sesion.usuario()))
            (a.get("tipo").equals("ZONA") ? zonas : circuitos).add(String.valueOf(a.get("valor")));
        red.circuitos().stream().filter(c -> zonas.contains(c.zona())).forEach(c -> circuitos.add(c.id()));
        return red.transformadores().stream().filter(t -> circuitos.contains(t.circuitoId()))
                .map(TopologiaRed.Transformador::id).collect(Collectors.toSet());
    }
}
