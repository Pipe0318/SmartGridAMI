package edu.icesi.smartgrid.ami.distribuida.cod;

import com.fasterxml.jackson.databind.JsonNode;
import com.rabbitmq.client.*;
import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.distribuida.mensajeria.TopologiaMensajeria;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Consumidor confiable de eventos (Inbox). Registra el id del evento y actualiza el estado del COD
 * en la misma transaccion, y solo despues confirma al broker. Si el mismo evento llega dos veces,
 * la segunda no hace nada.
 */
public final class ConsumidorConfiableEventos implements Runnable, AutoCloseable {
    private static final int MAX_INTENTOS = 5;

    private final BaseDatos base;
    private final IEventosEstadoPersistido destino;   // C7
    private final Runnable alReconectar;
    private final AtomicLong procesados = new AtomicLong();
    private final AtomicLong duplicados = new AtomicLong();
    private final AtomicLong aErrores = new AtomicLong();
    private final Thread hilo = new Thread(this, "consumidor-inbox");
    private volatile boolean activo = true;
    private volatile boolean conectado;
    private java.sql.Connection db;

    public ConsumidorConfiableEventos(BaseDatos base, IEventosEstadoPersistido destino, Runnable alReconectar) {
        this.base = base;
        this.destino = destino;
        this.alReconectar = alReconectar;
    }

    public void iniciar() { hilo.start(); }

    public java.util.Map<String, Object> estado() {
        return java.util.Map.of("conectado", conectado, "procesados", procesados.get(),
                "duplicados", duplicados.get(), "enviadosADlq", aErrores.get());
    }

    @Override
    public void run() {
        while (activo) {
            try (Connection conexion = TopologiaMensajeria.conectar("consumidor-confiable");
                 Channel canal = conexion.createChannel()) {
                TopologiaMensajeria.declarar(canal);
                canal.confirmSelect();
                canal.basicQos(100);
                canal.basicConsume(TopologiaMensajeria.COLA, false,
                        (etiqueta, mensaje) -> atender(canal, conexion, mensaje), etiqueta -> { });
                conectado = true;
                alReconectar.run();   // por si se perdio algo mientras no habia conexion
                while (activo && conexion.isOpen() && canal.isOpen()) Thread.sleep(200);
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                if (!activo) return;
                System.err.println("Consumidor: broker no disponible (" + e.getClass().getSimpleName() + ")");
            }
            conectado = false;
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
        }
    }

    private void atender(Channel canal, Connection conexion, Delivery mensaje) throws IOException {
        long etiqueta = mensaje.getEnvelope().getDeliveryTag();
        String id = mensaje.getProperties().getMessageId();
        try {
            if (id == null || mensaje.getBody().length > 65_536) throw new IllegalArgumentException("Evento invalido");
            JsonNode evento = Json.leer(new String(mensaje.getBody(), StandardCharsets.UTF_8));
            if (!id.equals(evento.path("idEvento").asText())) throw new IllegalArgumentException("Identidad inconsistente");
            if (registrar(id, evento)) {
                destino.alPersistirEstado(evento);
                procesados.incrementAndGet();
            } else {
                duplicados.incrementAndGet();
            }
            canal.basicAck(etiqueta, false);   // despues del commit del inbox
        } catch (SQLException | RuntimeException fallo) {
            reintentar(canal, conexion, mensaje, fallo);
        }
    }

    /** @return false si el evento ya se habia procesado */
    private boolean registrar(String id, JsonNode e) throws SQLException {
        if (db == null || db.isClosed()) {
            db = base.abrir();
            db.setAutoCommit(false);
        }
        try {
            boolean nuevo = Sql.ejecutar(db, "INSERT INTO rel.cod_inbox(id_evento) VALUES (?) ON CONFLICT DO NOTHING", id) == 1;
            if (nuevo) {
                Timestamp fecha = Timestamp.valueOf(DecodificadorR12.fecha(e.path("fechaHora").asText()));
                Sql.ejecutar(db, "UPDATE rel.cod_estado SET fecha_hora=?,estado_red=?,codigo=?,voltaje=?,potencia=? "
                                + "WHERE medidor_id=? AND (fecha_hora IS NULL OR fecha_hora <= ?)", fecha,
                        EstadoRed.valueOf(e.path("estadoRed").asText()).name(), e.path("codigo").asText(),
                        e.path("voltaje").asDouble(), e.path("potencia").asDouble(), e.path("medidorId").asText(), fecha);
            }
            db.commit();
            return nuevo;
        } catch (SQLException ex) {
            try { db.close(); } catch (SQLException ignorada) { /* conexion rota */ }
            db = null;
            throw ex;
        }
    }

    private void reintentar(Channel canal, Connection conexion, Delivery mensaje, Exception fallo) {
        var cabeceras = new HashMap<String, Object>();
        if (mensaje.getProperties().getHeaders() != null) cabeceras.putAll(mensaje.getProperties().getHeaders());
        int intento = cabeceras.get("x-intento") instanceof Number n ? n.intValue() + 1 : 1;
        cabeceras.put("x-intento", intento);
        cabeceras.put("x-error", fallo.getClass().getSimpleName());
        boolean descartar = fallo instanceof IllegalArgumentException || intento >= MAX_INTENTOS;
        try {
            var propiedades = mensaje.getProperties().builder().headers(cabeceras).deliveryMode(2).build();
            canal.basicPublish(descartar ? TopologiaMensajeria.EXCHANGE_ERRORES : "",
                    descartar ? TopologiaMensajeria.COLA_ERRORES : TopologiaMensajeria.COLA_REINTENTO,
                    propiedades, mensaje.getBody());
            canal.basicAck(mensaje.getEnvelope().getDeliveryTag(), false);
            if (descartar) aErrores.incrementAndGet();
        } catch (IOException e) {
            conexion.abort();   // sin ack: el broker lo vuelve a entregar
        }
    }

    @Override
    public void close() {
        activo = false;
        hilo.interrupt();
        try { hilo.join(3000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
