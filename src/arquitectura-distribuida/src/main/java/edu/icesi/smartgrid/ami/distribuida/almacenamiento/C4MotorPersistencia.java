package edu.icesi.smartgrid.ami.distribuida.almacenamiento;

import com.zeroc.Ice.Current;
import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.contratos.*;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * C4. Motor de persistencia. Las escrituras de telemetria entran a una cola acotada y unos pocos
 * escritores las juntan en transacciones grandes (group commit). La respuesta al worker se envia
 * solo despues del COMMIT, asi un acuse significa que el dato ya esta en disco.
 */
public final class C4MotorPersistencia implements AutoCloseable {
    private static final int MAX_LOTE = 1000;

    private record Pedido(List<RepositorioAmi.Registro> registros, CompletableFuture<Acuse[]> respuesta) { }

    private final BaseDatos base;
    private final TopologiaRed red;
    private final BlockingQueue<Pedido> cola;
    private final List<Thread> escritores = new ArrayList<>();
    private final List<RepositorioAmi> repositorios = new CopyOnWriteArrayList<>();
    private final ThreadLocal<RepositorioAmi> repositorioConsulta;
    private final AtomicLong persistidos = new AtomicLong();
    private final AtomicLong transacciones = new AtomicLong();
    private volatile boolean activo = true;

    public C4MotorPersistencia(BaseDatos base, TopologiaRed red, int hilos, int capacidad) throws SQLException {
        this.base = base;
        this.red = red;
        this.cola = new ArrayBlockingQueue<>(capacidad);
        this.repositorioConsulta = ThreadLocal.withInitial(() -> {
            try { return nuevoRepositorio(); }
            catch (SQLException e) { throw new IllegalStateException(e); }
        });
        for (int i = 0; i < hilos; i++) {
            var repositorio = nuevoRepositorio();
            var hilo = new Thread(() -> escribir(repositorio), "c4-escritor-" + i);
            escritores.add(hilo);
            hilo.start();
        }
    }

    private RepositorioAmi nuevoRepositorio() throws SQLException {
        var r = new RepositorioAmi(base, red.dispositivos());
        repositorios.add(r);
        return r;
    }

    public String estado() {
        return Json.escribir(Map.of("persistidos", persistidos.get(), "transacciones", transacciones.get(),
                "enCola", cola.size()));
    }

    private void escribir(RepositorioAmi repositorio) {
        var tanda = new ArrayList<Pedido>();
        while (activo || !cola.isEmpty()) {
            tanda.clear();
            try {
                var primero = cola.poll(100, TimeUnit.MILLISECONDS);
                if (primero == null) continue;
                tanda.add(primero);
            } catch (InterruptedException e) { return; }
            int total = tanda.getFirst().registros().size();
            // se llevan los pedidos que ya estaban esperando, sin demorar al primero
            Pedido siguiente;
            while (total < MAX_LOTE && (siguiente = cola.poll()) != null) {
                tanda.add(siguiente);
                total += siguiente.registros().size();
            }
            var lote = new ArrayList<RepositorioAmi.Registro>(total);
            tanda.forEach(p -> lote.addAll(p.registros()));
            try {
                var resultados = repositorio.guardar(lote, true);
                transacciones.incrementAndGet();
                int desde = 0;
                for (var pedido : tanda) {
                    var acuses = new Acuse[pedido.registros().size()];
                    for (int i = 0; i < acuses.length; i++) {
                        var r = resultados.get(desde + i);
                        if (r.estado().equals(RepositorioAmi.PERSISTIDO)) persistidos.incrementAndGet();
                        acuses[i] = new Acuse(r.idMensaje(), r.estado(), r.detalle());
                    }
                    desde += acuses.length;
                    pedido.respuesta().complete(acuses);
                }
            } catch (SQLException | RuntimeException e) {
                System.err.println("C4: no se pudo guardar un lote: " + e.getMessage());
                tanda.forEach(p -> p.respuesta().completeExceptionally(new ServicioNoDisponible("base de datos")));
            }
        }
    }

    private static CatalogoEventos.Clasificacion clasificacion(Evento e, String codigo, String estadoRed) {
        return new CatalogoEventos.Clasificacion(e.presente, codigo, e.presente ? e.categoria : "NINGUNA",
                e.presente ? e.prioridad : 4, EstadoRed.valueOf(estadoRed), true);
    }

    // ------------------------------------------------------------ IAlmacenamientoTelemetria
    public IAlmacenamientoTelemetria almacenamientoTelemetria() {
        return (lote, actual) -> {
            var registros = new ArrayList<RepositorioAmi.Registro>(lote.length);
            try {
                for (var r : lote) {
                    var d = r.datos;
                    var lectura = new LecturaR12(d.medidorId, d.transformadorId, DecodificadorR12.fecha(d.fechaHora),
                            d.voltajeRms, d.potenciaActivaKw, d.energiaAcumuladaKwh, d.codigoEvento);
                    registros.add(new RepositorioAmi.Registro(d.idMensaje, d.origen, lectura,
                            clasificacion(r.evento, r.evento.presente ? r.evento.codigo : d.codigoEvento, r.estadoRed)));
                }
            } catch (IllegalArgumentException e) {
                return CompletableFuture.failedFuture(new ServicioNoDisponible("lote invalido: " + e.getMessage()));
            }
            var pedido = new Pedido(registros, new CompletableFuture<>());
            if (!activo || !cola.offer(pedido))
                return CompletableFuture.failedFuture(new ServicioNoDisponible("C4 saturado"));
            return pedido.respuesta();
        };
    }

    // ------------------------------------------------------------ IAlmacenamientoEventos
    public IAlmacenamientoEventos almacenamientoEventos() {
        return new IAlmacenamientoEventos() {
            @Override
            public Acuse almacenarReporte(ReporteCampo r, Evento e, Current actual) throws ServicioNoDisponible {
                try {
                    var reporte = new RepositorioAmi.Reporte(r.idMensaje, r.tecnicoId, r.transformadorId, r.medidorId,
                            r.tipoEvento, DecodificadorR12.fecha(r.fechaHora), r.observacion);
                    var res = repositorioConsulta.get().guardarReporte(reporte, clasificacion(e, e.codigo, e.estadoRed), true);
                    return new Acuse(res.idMensaje(), res.estado(), res.detalle());
                } catch (SQLException | IllegalStateException ex) { throw new ServicioNoDisponible("base de datos"); }
            }

            @Override
            public Evento[] consultarEventos(int limite, Current actual) throws ServicioNoDisponible {
                return leer(db -> Sql.consultar(db, "SELECT id_mensaje,activo_id,transformador_id,codigo,categoria,prioridad,"
                                + "estado_red,fecha_hora,fuente FROM ev.eventos ORDER BY registrado DESC LIMIT ?",
                        f -> new Evento(true, f.getString(1), f.getString(2), f.getString(3), f.getString(4), f.getString(5),
                                f.getInt(6), f.getString(7), fecha(f.getTimestamp(8)), f.getString(9)),
                        Math.max(1, Math.min(limite, 500)))).toArray(Evento[]::new);
            }
        };
    }

    // ------------------------------------------------------------ IConsultaUltimoEstado
    public IConsultaUltimoEstado consultaUltimoEstado() {
        return actual -> leer(db -> Sql.consultar(db, "SELECT medidor_id,transformador_id,fecha_hora,estado_red,codigo,voltaje,potencia "
                        + "FROM rel.ultimo_estado ORDER BY medidor_id",
                f -> new EstadoMedidor(f.getString(1), f.getString(2), fecha(f.getTimestamp(3)), f.getString(4),
                        f.getString(5), f.getDouble(6), f.getDouble(7)))).toArray(EstadoMedidor[]::new);
    }

    // ------------------------------------------------------------ IConsultaDatosConsumo
    public IConsultaDatosConsumo consultaDatosConsumo() {
        return new IConsultaDatosConsumo() {
            @Override
            public String consumoMensual(String medidorId, Current actual) throws ServicioNoDisponible {
                return Json.escribir(leer(db -> Sql.mapas(db, "SELECT mes, transformador_id, energia_kwh, muestras "
                        + "FROM rel.consumo_mensual WHERE medidor_id = ? ORDER BY mes", medidorId)));
            }

            @Override
            public String datosCalidad(String zona, Current actual) throws ServicioNoDisponible {
                return Json.escribir(leer(db -> Sql.mapas(db,
                        "SELECT c.zona, q.mes, count(DISTINCT q.transformador_id) AS transformadores, "
                                + "sum(q.muestras) AS muestras, sum(q.fuera_tension) AS fuera_tension, "
                                + "sum(q.sin_servicio) AS sin_servicio, sum(q.manipulacion) AS manipulacion, "
                                + "(SELECT count(*) FROM ev.reportes r JOIN rel.transformadores t2 ON t2.id = r.transformador_id "
                                + "  JOIN rel.circuitos c2 ON c2.id = t2.circuito_id WHERE c2.zona = c.zona "
                                + "  AND to_char(r.fecha_hora,'YYYY-MM') = q.mes) AS reportes_campo "
                                + "FROM rel.calidad_mensual q JOIN rel.transformadores t ON t.id = q.transformador_id "
                                + "JOIN rel.circuitos c ON c.id = t.circuito_id WHERE (? = '' OR c.zona = ?) "
                                + "GROUP BY c.zona, q.mes ORDER BY c.zona, q.mes", zona, zona)));
            }
        };
    }

    /** Parte de IConsultaHistorica que sale de la base (el historico CSV lo sirve la otra parte). */
    public String lecturasRecientes(String medidorId, int limite) throws SQLException {
        return Json.escribir(repositorioConsulta.get().consultar(db -> Sql.mapas(db,
                "SELECT fecha_hora, voltaje, potencia_kw, energia_kwh, codigo FROM ts.lecturas WHERE medidor_id = ? "
                        + "ORDER BY fecha_hora DESC LIMIT ?", medidorId, limite)));
    }

    private <T> T leer(RepositorioAmi.Consulta<T> consulta) throws ServicioNoDisponible {
        try { return repositorioConsulta.get().consultar(consulta); }
        catch (SQLException | IllegalStateException e) { throw new ServicioNoDisponible("base de datos"); }
    }

    private static String fecha(java.sql.Timestamp t) {
        return t == null ? "" : DecodificadorR12.FORMATO.format(t.toLocalDateTime());
    }

    @Override
    public void close() {
        activo = false;
        for (var hilo : escritores) {
            try { hilo.join(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        repositorios.forEach(RepositorioAmi::close);
    }
}
