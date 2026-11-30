package edu.icesi.smartgrid.ami.distribuida.cod;

import com.fasterxml.jackson.databind.JsonNode;
import edu.icesi.smartgrid.ami.comun.EstadoRed;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import edu.icesi.smartgrid.ami.contratos.IConsultaEstadoEventosPrx;
import edu.icesi.smartgrid.ami.contratos.IConsultaUltimoEstadoPrx;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * C7. Monitor georreferenciado (R4, R9). Es el sujeto del Observer: recibe los cambios que C4
 * confirmo, actualiza el estado en memoria y avisa solo a los observadores a los que les interesa.
 */
public final class C7MonitorGeorreferenciado
        implements IMapaEstadoRed, IVisualizacionZonasOperador, IActualizacionesMapa, IEventosEstadoPersistido {

    private record Estado(EstadoRed estado, String fechaHora, String codigo, double voltaje, double potencia) { }

    private static final Estado SIN_DATOS = new Estado(EstadoRed.NORMAL, "", "SIN_DATOS", 0, 0);

    private final TopologiaRed red;                          // IConsultaTopologia (C6)
    private final IConsultaAsignaciones asignaciones;        // C5
    private final IConsultaUltimoEstadoPrx ultimoEstado;     // C4
    private final IConsultaEstadoEventosPrx eventos;         // C3
    private final Map<String, Estado> estados = new ConcurrentHashMap<>();
    private final Map<String, List<String>> dispositivosDe = new HashMap<>();
    private final Map<String, TopologiaRed.Transformador> transformadores = new LinkedHashMap<>();
    private final List<ObservadorRed> observadores = new CopyOnWriteArrayList<>();
    private final AtomicLong notificaciones = new AtomicLong();

    public C7MonitorGeorreferenciado(IConsultaTopologiaLocal topologia, IConsultaAsignaciones asignaciones,
            IConsultaUltimoEstadoPrx ultimoEstado, IConsultaEstadoEventosPrx eventos) {
        this.red = topologia.red();
        this.asignaciones = asignaciones;
        this.ultimoEstado = ultimoEstado;
        this.eventos = eventos;
        red.transformadores().forEach(t -> transformadores.put(t.id(), t));
        red.dispositivos().forEach((medidor, t) -> dispositivosDe.computeIfAbsent(t, k -> new ArrayList<>()).add(medidor));
    }

    /** Carga inicial y resincronizacion despues de una desconexion, usando IConsultaUltimoEstado. */
    public boolean resincronizar() {
        try {
            for (var e : ultimoEstado.ultimoEstado())
                aplicar(e.medidorId, new Estado(EstadoRed.valueOf(e.estadoRed), e.fechaHora, e.codigoEvento,
                        e.voltajeRms, e.potenciaActivaKw));
            return true;
        } catch (ServicioNoDisponible | com.zeroc.Ice.LocalException e) {
            return false;
        }
    }

    /** Un dato mas viejo que el que ya se tiene no cambia el mapa. */
    private boolean aplicar(String medidor, Estado nuevo) {
        var resultado = estados.merge(medidor, nuevo,
                (actual, entrante) -> entrante.fechaHora().compareTo(actual.fechaHora()) >= 0 ? entrante : actual);
        return resultado == nuevo;
    }

    private EstadoRed estadoTransformador(String id) {
        return dispositivosDe.getOrDefault(id, List.of()).stream()
                .map(d -> estados.getOrDefault(d, SIN_DATOS).estado()).reduce(EstadoRed.NORMAL, EstadoRed::peor);
    }

    @Override
    public void alPersistirEstado(JsonNode n) {
        String medidor = n.path("medidorId").asText();
        String transformador = n.path("transformadorId").asText();
        var t = transformadores.get(transformador);
        if (t == null) return;
        boolean cambio = aplicar(medidor, new Estado(EstadoRed.valueOf(n.path("estadoRed").asText()),
                n.path("fechaHora").asText(), n.path("codigo").asText(), n.path("voltaje").asDouble(),
                n.path("potencia").asDouble()));
        var mensaje = new LinkedHashMap<String, Object>();
        mensaje.put("tipo", "cambio");
        mensaje.put("idEvento", n.path("idEvento").asText());
        mensaje.put("clase", n.path("tipo").asText());
        mensaje.put("medidorId", medidor);
        mensaje.put("transformadorId", transformador);
        mensaje.put("circuitoId", t.circuitoId());
        mensaje.put("estadoMedidor", n.path("estadoRed").asText());
        mensaje.put("estadoTransformador", estadoTransformador(transformador));
        mensaje.put("codigo", n.path("codigo").asText());
        mensaje.put("prioridad", n.path("prioridad").asInt());
        mensaje.put("fechaHora", n.path("fechaHora").asText());
        mensaje.put("vigente", cambio);
        String json = Json.escribir(mensaje);
        for (var o : observadores) {
            if (o.interesadoEn(transformador)) {
                o.notificar(json);
                notificaciones.incrementAndGet();
            }
        }
    }

    @Override
    public Map<String, Object> mapa(Set<String> visibles) {
        var lista = new ArrayList<Map<String, Object>>();
        var porCircuito = new TreeMap<String, EstadoRed>();
        for (var t : transformadores.values()) {
            if (!visibles.contains(t.id())) continue;
            EstadoRed estado = estadoTransformador(t.id());
            porCircuito.merge(t.circuitoId(), estado, EstadoRed::peor);
            long alertas = dispositivosDe.getOrDefault(t.id(), List.of()).stream()
                    .filter(d -> estados.getOrDefault(d, SIN_DATOS).estado() != EstadoRed.NORMAL).count();
            lista.add(Map.of("id", t.id(), "circuitoId", t.circuitoId(), "latitud", t.latitud(),
                    "longitud", t.longitud(), "barrio", t.barrio(), "capacidadKva", t.capacidadKva(),
                    "estado", estado, "dispositivosConAlerta", alertas));
        }
        var circuitos = red.circuitos().stream().filter(c -> porCircuito.containsKey(c.id()))
                .map(c -> Map.of("id", c.id(), "nombre", c.nombre(), "zona", c.zona(), "estado", porCircuito.get(c.id())))
                .toList();
        return Map.of("circuitos", circuitos, "transformadores", lista);
    }

    @Override
    public Map<String, Object> detalleTransformador(TokenSesion sesion, String id) throws SQLException {
        if (!transformadores.containsKey(id)) throw new NoSuchElementException("Transformador desconocido");
        if (!asignaciones.transformadoresVisibles(sesion).contains(id))
            throw new ServidorHttp.Prohibido("Ese transformador no esta en tus zonas o circuitos");
        var medidores = new ArrayList<Map<String, Object>>();
        for (String d : dispositivosDe.getOrDefault(id, List.of())) {
            var e = estados.getOrDefault(d, SIN_DATOS);
            var m = red.medidores().stream().filter(x -> x.id().equals(d)).findFirst().orElse(null);
            var fila = new LinkedHashMap<String, Object>();
            fila.put("id", d);
            fila.put("tipo", m == null ? "Macromedidor" : m.tipoUsuario());
            fila.put("estado", e.estado());
            fila.put("codigo", e.codigo());
            fila.put("fechaHora", e.fechaHora());
            fila.put("voltaje", e.voltaje());
            fila.put("potenciaKw", e.potencia());
            if (m != null) {
                fila.put("latitud", m.latitud());
                fila.put("longitud", m.longitud());
            }
            medidores.add(fila);
        }
        var t = transformadores.get(id);
        return Map.of("id", id, "circuitoId", t.circuitoId(), "barrio", t.barrio(),
                "estado", estadoTransformador(id), "medidores", medidores);
    }

    /** Ultimos eventos (IConsultaEstadoEventos de C3), filtrados por lo que la sesion puede ver. */
    public List<Map<String, Object>> eventosRecientes(Set<String> visibles, int limite) throws ServicioNoDisponible {
        try {
            return Arrays.stream(eventos.eventosRecientes(Math.min(500, limite * 4)))
                    .filter(e -> visibles.contains(e.transformadorId)).limit(limite)
                    .map(e -> Map.<String, Object>of("activoId", e.activoId, "transformadorId", e.transformadorId,
                            "codigo", e.codigo, "categoria", e.categoria, "prioridad", e.prioridad,
                            "estado", e.estadoRed, "fechaHora", e.fechaHora, "fuente", e.fuente))
                    .toList();
        } catch (com.zeroc.Ice.LocalException e) {
            throw new ServicioNoDisponible("El cluster de ingesta no responde");
        }
    }

    @Override
    public void suscribir(ObservadorRed observador) { observadores.add(observador); }

    @Override
    public void retirar(ObservadorRed observador) { observadores.remove(observador); }

    public int observadores() { return observadores.size(); }

    public long notificaciones() { return notificaciones.get(); }
}
