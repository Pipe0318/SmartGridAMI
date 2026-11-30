package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.TokenSesion;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import edu.icesi.smartgrid.ami.contratos.EstadoMedidor;
import edu.icesi.smartgrid.ami.contratos.IConsultaUltimoEstadoPrx;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.sql.SQLException;
import java.util.*;

/** C6. Gestor de topologia: la jerarquia circuito -> transformador -> medidores. */
public final class C6GestorTopologia implements IConsultaTopologiaLocal, IConsultaJerarquiaRed {
    private final TopologiaRed red;
    private final IConsultaUltimoEstadoPrx ultimoEstado;   // C4
    private IConsultaAsignaciones asignaciones;            // C5

    public C6GestorTopologia(TopologiaRed red, IConsultaUltimoEstadoPrx ultimoEstado) {
        this.red = red;
        this.ultimoEstado = ultimoEstado;
    }

    void conectar(IConsultaAsignaciones consulta) { this.asignaciones = consulta; }

    @Override
    public TopologiaRed red() { return red; }

    @Override
    public List<Map<String, Object>> jerarquia(TokenSesion sesion) throws SQLException {
        var visibles = asignaciones.transformadoresVisibles(sesion);
        var estados = new HashMap<String, EstadoMedidor>();
        try {
            for (var e : ultimoEstado.ultimoEstado()) estados.put(e.medidorId, e);
        } catch (ServicioNoDisponible | com.zeroc.Ice.LocalException e) {
            // sin C4 igual se muestra la estructura, solo que sin ultimo estado
        }
        var salida = new ArrayList<Map<String, Object>>();
        for (var c : red.circuitos()) {
            var transformadores = new ArrayList<Map<String, Object>>();
            for (var t : red.transformadores()) {
                if (!t.circuitoId().equals(c.id()) || !visibles.contains(t.id())) continue;
                var medidores = red.medidores().stream().filter(m -> m.transformadorId().equals(t.id())).map(m -> {
                    var e = estados.get(m.id());
                    return Map.<String, Object>of("id", m.id(), "tipoUsuario", m.tipoUsuario(),
                            "estado", e == null ? "NORMAL" : e.estadoRed, "ultimaLectura", e == null ? "" : e.fechaHora);
                }).toList();
                transformadores.add(Map.of("id", t.id(), "macromedidor", t.macromedidorId(),
                        "capacidadKva", t.capacidadKva(), "barrio", t.barrio(), "medidores", medidores));
            }
            if (!transformadores.isEmpty())
                salida.add(Map.of("id", c.id(), "nombre", c.nombre(), "zona", c.zona(), "transformadores", transformadores));
        }
        return salida;
    }
}
