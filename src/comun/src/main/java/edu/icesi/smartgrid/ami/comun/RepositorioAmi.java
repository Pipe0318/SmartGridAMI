package edu.icesi.smartgrid.ami.comun;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Escritura de lecturas, eventos y estado. La comparten el monolito y C4 para que la diferencia
 * medida entre las dos sea la arquitectura y no el SQL.
 *
 * <p>Una instancia usa una sola conexion y no se comparte entre hilos.</p>
 */
public final class RepositorioAmi implements AutoCloseable {
    public static final String PERSISTIDO = "PERSISTIDO";
    public static final String DUPLICADO = "DUPLICADO";
    public static final String RECHAZADO = "RECHAZADO";

    public record Registro(String idMensaje, String origen, LecturaR12 lectura,
                           CatalogoEventos.Clasificacion clasificacion) { }

    public record Resultado(String idMensaje, String estado, String detalle) { }

    public record Reporte(String idMensaje, String tecnicoId, String transformadorId, String medidorId,
                          String tipo, LocalDateTime fechaHora, String observacion) { }

    private final BaseDatos base;
    private final Map<String, String> dispositivos;   // medidor -> transformador
    private Connection db;

    public RepositorioAmi(BaseDatos base, Map<String, String> dispositivos) throws SQLException {
        this.base = base;
        this.dispositivos = Map.copyOf(dispositivos);
        conexion();
    }

    private Connection conexion() throws SQLException {
        if (db == null || db.isClosed()) {
            db = base.abrir();
            db.setAutoCommit(false);
        }
        return db;
    }

    @FunctionalInterface private interface Trabajo<T> { T hacer(Connection db) throws SQLException; }

    /** Transaccion con reintento ante interbloqueo o conexion caida. */
    private <T> T transaccion(Trabajo<T> trabajo) throws SQLException {
        for (int intento = 1; ; intento++) {
            try {
                var c = conexion();
                T resultado = trabajo.hacer(c);
                c.commit();
                return resultado;
            } catch (SQLException e) {
                boolean reintentable = e.getSQLState() != null
                        && (e.getSQLState().startsWith("40") || e.getSQLState().startsWith("08"));
                try {
                    if (db != null && !db.isClosed()) db.rollback();
                } catch (SQLException ignorada) { close(); }
                if (e.getSQLState() != null && e.getSQLState().startsWith("08")) close();
                if (!reintentable || intento >= 3) throw e;
            }
        }
    }

    /**
     * Guarda un lote en una sola transaccion. El monolito la llama con lotes de 1.
     *
     * @param publicar si es true deja en el outbox las notificaciones de cambio de estado y alarmas
     */
    public List<Resultado> guardar(List<Registro> lote, boolean publicar) throws SQLException {
        var respuesta = new Resultado[lote.size()];
        var validos = new ArrayList<Integer>();
        for (int i = 0; i < lote.size(); i++) {
            var r = lote.get(i);
            String esperado = dispositivos.get(r.lectura().medidorId());
            if (r.lectura().transformadorId().equals(esperado)) validos.add(i);
            else respuesta[i] = new Resultado(r.idMensaje(), RECHAZADO,
                    esperado == null ? "medidor desconocido" : "el medidor no pertenece a ese transformador");
        }
        if (validos.isEmpty()) return Arrays.asList(respuesta);

        return transaccion(c -> {
            var nuevos = registrarMensajes(c, validos.stream().map(i -> lote.get(i).idMensaje()).sorted().toList());
            var guardados = new ArrayList<Registro>();
            for (int i : validos) {
                var r = lote.get(i);
                boolean esNuevo = nuevos.remove(r.idMensaje());   // repetido dentro del mismo lote tambien cuenta
                respuesta[i] = new Resultado(r.idMensaje(), esNuevo ? PERSISTIDO : DUPLICADO, "");
                if (esNuevo) guardados.add(r);
            }
            if (guardados.isEmpty()) return Arrays.asList(respuesta);

            try (var lecturas = c.prepareStatement("INSERT INTO ts.lecturas(medidor_id,transformador_id,fecha_hora,origen,"
                    + "voltaje,potencia_kw,energia_kwh,codigo,id_mensaje) VALUES (?,?,?,?,?,?,?,?,?)");
                 var eventos = c.prepareStatement("INSERT INTO ev.eventos(id_mensaje,activo_id,transformador_id,codigo,"
                         + "categoria,prioridad,estado_red,fecha_hora,fuente) VALUES (?,?,?,?,?,?,?,?,?)")) {
                boolean hayEventos = false;
                for (var r : guardados) {
                    var l = r.lectura();
                    poner(lecturas, l.medidorId(), l.transformadorId(), Timestamp.valueOf(l.fechaHora()), r.origen(),
                            l.voltajeRms(), l.potenciaActivaKw(), l.energiaAcumuladaKwh(), l.codigoEvento(), r.idMensaje());
                    lecturas.addBatch();
                    var k = r.clasificacion();
                    if (k.esEvento()) {
                        poner(eventos, r.idMensaje(), l.medidorId(), l.transformadorId(), k.codigo(), k.categoria(),
                                k.prioridad(), k.estado().name(), Timestamp.valueOf(l.fechaHora()), r.origen());
                        eventos.addBatch();
                        hayEventos = true;
                    }
                }
                lecturas.executeBatch();
                if (hayEventos) eventos.executeBatch();
            }
            actualizarEstado(c, guardados, publicar);
            return Arrays.asList(respuesta);
        });
    }

    private static Set<String> registrarMensajes(Connection c, List<String> ids) throws SQLException {
        var arreglo = c.createArrayOf("text", ids.toArray());
        return new HashSet<>(Sql.consultar(c,
                "INSERT INTO ts.mensajes(id_mensaje) SELECT unnest(?::text[]) ON CONFLICT DO NOTHING RETURNING id_mensaje",
                r -> r.getString(1), arreglo));
    }

    private record Previo(String estado, LocalDateTime fecha) { }

    private void actualizarEstado(Connection c, List<Registro> guardados, boolean publicar) throws SQLException {
        var ultimos = new TreeMap<String, Registro>();
        for (var r : guardados)
            ultimos.merge(r.lectura().medidorId(), r,
                    (a, b) -> b.lectura().fechaHora().isBefore(a.lectura().fechaHora()) ? a : b);
        // se bloquean en orden para que dos escritores no se crucen
        var previos = new HashMap<String, Previo>();
        Sql.consultar(c, "SELECT medidor_id,estado_red,fecha_hora FROM rel.ultimo_estado WHERE medidor_id = ANY(?) "
                + "ORDER BY medidor_id FOR UPDATE", r -> previos.put(r.getString(1), new Previo(r.getString(2),
                        r.getTimestamp(3) == null ? null : r.getTimestamp(3).toLocalDateTime())),
                c.createArrayOf("text", ultimos.keySet().toArray()));
        var cambiaron = new HashMap<String, String>();   // id de mensaje -> estado anterior
        try (var upd = c.prepareStatement("UPDATE rel.ultimo_estado SET fecha_hora=?,estado_red=?,codigo=?,voltaje=?,potencia=? WHERE medidor_id=?")) {
            boolean hay = false;
            for (var r : ultimos.values()) {
                var l = r.lectura();
                var previo = previos.get(l.medidorId());
                if (previo == null || (previo.fecha() != null && l.fechaHora().isBefore(previo.fecha()))) continue;   // llego atrasada
                poner(upd, Timestamp.valueOf(l.fechaHora()), r.clasificacion().estado().name(), r.clasificacion().codigo(),
                        l.voltajeRms(), l.potenciaActivaKw(), l.medidorId());
                upd.addBatch();
                hay = true;
                if (!previo.estado().equals(r.clasificacion().estado().name())) cambiaron.put(r.idMensaje(), previo.estado());
            }
            if (hay) upd.executeBatch();
        }
        if (!publicar) return;
        try (var outbox = c.prepareStatement("INSERT INTO ev.outbox(id_evento,contenido) VALUES (?,?)")) {
            boolean hay = false;
            for (var r : guardados) {
                var k = r.clasificacion();
                boolean alarma = k.esEvento() && k.prioridad() <= 2;
                if (!alarma && !cambiaron.containsKey(r.idMensaje())) continue;
                var l = r.lectura();
                poner(outbox, r.idMensaje(), notificacion(r.idMensaje(), alarma ? "ALARMA" : "ESTADO", l.medidorId(),
                        l.transformadorId(), k.estado().name(), cambiaron.getOrDefault(r.idMensaje(), k.estado().name()),
                        k.codigo(), k.prioridad(), DecodificadorR12.FORMATO.format(l.fechaHora()),
                        l.voltajeRms(), l.potenciaActivaKw()));
                outbox.addBatch();
                hay = true;
            }
            if (hay) outbox.executeBatch();
        }
    }

    private static String notificacion(String id, String tipo, String medidor, String transformador, String estado,
            String anterior, String codigo, int prioridad, String fecha, double voltaje, double potencia) {
        var m = new LinkedHashMap<String, Object>();
        m.put("idEvento", id);
        m.put("tipo", tipo);
        m.put("medidorId", medidor);
        m.put("transformadorId", transformador);
        m.put("estadoRed", estado);
        m.put("estadoAnterior", anterior);
        m.put("codigo", codigo);
        m.put("prioridad", prioridad);
        m.put("fechaHora", fecha);
        m.put("voltaje", voltaje);
        m.put("potencia", potencia);
        return Json.escribir(m);
    }

    /** Reporte de cuadrilla: queda como reporte y como evento, y cambia el estado del activo. */
    public Resultado guardarReporte(Reporte reporte, CatalogoEventos.Clasificacion k, boolean publicar) throws SQLException {
        // el dataset a veces escribe MACRO-T101 en vez de MACRO-T-101
        String medidor = reporte.medidorId().isBlank() || reporte.medidorId().startsWith("MACRO-T")
                ? "MACRO-" + reporte.transformadorId() : reporte.medidorId();
        if (!reporte.transformadorId().equals(dispositivos.get(medidor)))
            return new Resultado(reporte.idMensaje(), RECHAZADO, "activo desconocido o de otro transformador");
        return transaccion(c -> {
            if (registrarMensajes(c, List.of(reporte.idMensaje())).isEmpty())
                return new Resultado(reporte.idMensaje(), DUPLICADO, "");
            Timestamp fecha = Timestamp.valueOf(reporte.fechaHora());
            Sql.ejecutar(c, "INSERT INTO ev.reportes VALUES (?,?,?,?,?,?,?)", reporte.idMensaje(), reporte.tecnicoId(),
                    reporte.transformadorId(), medidor, reporte.tipo(), fecha, reporte.observacion());
            Sql.ejecutar(c, "INSERT INTO ev.eventos(id_mensaje,activo_id,transformador_id,codigo,categoria,prioridad,estado_red,fecha_hora,fuente) "
                    + "VALUES (?,?,?,?,?,?,?,?,'FIELD_TERMINAL')", reporte.idMensaje(), medidor, reporte.transformadorId(),
                    k.codigo(), k.categoria(), k.prioridad(), k.estado().name(), fecha);
            Sql.ejecutar(c, "UPDATE rel.ultimo_estado SET fecha_hora=GREATEST(COALESCE(fecha_hora,?),?),estado_red=?,codigo=? WHERE medidor_id=?",
                    fecha, fecha, k.estado().name(), k.codigo(), medidor);
            if (publicar)
                Sql.ejecutar(c, "INSERT INTO ev.outbox(id_evento,contenido) VALUES (?,?)", reporte.idMensaje(),
                        notificacion(reporte.idMensaje(), "REPORTE_CAMPO", medidor, reporte.transformadorId(),
                                k.estado().name(), k.estado().name(), k.codigo(), k.prioridad(),
                                DecodificadorR12.FORMATO.format(reporte.fechaHora()), 0, 0));
            return new Resultado(reporte.idMensaje(), PERSISTIDO, "");
        });
    }

    @FunctionalInterface public interface Envio {
        /** Publica el lote y solo retorna cuando el broker lo confirmo. */
        void publicar(List<Map.Entry<String, String>> idYContenido) throws Exception;
    }

    /** Transactional Outbox: toma pendientes, publica y los marca, todo en una transaccion. */
    public int relevarOutbox(int maximo, Envio envio) throws Exception {
        var c = conexion();
        try {
            var secuencias = new ArrayList<Long>();
            var mensajes = new ArrayList<Map.Entry<String, String>>();
            Sql.consultar(c, "SELECT seq,id_evento,contenido FROM ev.outbox WHERE NOT publicado ORDER BY seq LIMIT ? FOR UPDATE SKIP LOCKED",
                    r -> {
                        secuencias.add(r.getLong(1));
                        return mensajes.add(Map.entry(r.getString(2), r.getString(3)));
                    }, maximo);
            if (!mensajes.isEmpty()) {
                envio.publicar(mensajes);
                Sql.ejecutar(c, "UPDATE ev.outbox SET publicado=true WHERE seq = ANY(?)",
                        c.createArrayOf("bigint", secuencias.toArray()));
            }
            c.commit();
            return mensajes.size();
        } catch (Exception e) {
            try { c.rollback(); } catch (SQLException ignorada) { close(); }
            throw e;
        }
    }

    public <T> T consultar(Consulta<T> consulta) throws SQLException {
        return transaccion(consulta::en);
    }

    @FunctionalInterface public interface Consulta<T> { T en(Connection db) throws SQLException; }

    private static void poner(java.sql.PreparedStatement p, Object... valores) throws SQLException {
        for (int i = 0; i < valores.length; i++) p.setObject(i + 1, valores[i]);
    }

    @Override
    public void close() {
        if (db != null) {
            try { db.close(); } catch (SQLException ignorada) { /* ya estaba rota */ }
            db = null;
        }
    }
}
