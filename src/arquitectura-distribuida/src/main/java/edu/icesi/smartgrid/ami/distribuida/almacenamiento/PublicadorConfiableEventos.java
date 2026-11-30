package edu.icesi.smartgrid.ami.distribuida.almacenamiento;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import edu.icesi.smartgrid.ami.comun.RepositorioAmi;
import edu.icesi.smartgrid.ami.distribuida.mensajeria.TopologiaMensajeria;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Publicador confiable de eventos (Transactional Outbox). Lee del outbox lo que C4 dejo
 * confirmado en la base y lo publica en RabbitMQ con publisher confirms; solo entonces lo marca.
 * Si el broker esta caido, los eventos se quedan en la base y salen cuando vuelva.
 */
public final class PublicadorConfiableEventos implements Runnable, AutoCloseable {
    private final RepositorioAmi repositorio;
    private final AtomicLong publicados = new AtomicLong();
    private final AtomicBoolean devueltos = new AtomicBoolean();
    private volatile boolean activo = true;
    private volatile boolean conectado;
    private final Thread hilo = new Thread(this, "publicador-outbox");

    public PublicadorConfiableEventos(RepositorioAmi repositorio) { this.repositorio = repositorio; }

    public void iniciar() { hilo.start(); }

    public long publicados() { return publicados.get(); }

    public boolean conectado() { return conectado; }

    @Override
    public void run() {
        while (activo) {
            try (Connection conexion = TopologiaMensajeria.conectar("publicador-confiable");
                 Channel canal = conexion.createChannel()) {
                TopologiaMensajeria.declarar(canal);
                canal.confirmSelect();
                canal.addReturnListener(r -> devueltos.set(true));
                conectado = true;
                while (activo && canal.isOpen()) {
                    int enviados = repositorio.relevarOutbox(200, lote -> publicar(canal, lote));
                    publicados.addAndGet(enviados);
                    if (enviados == 0) Thread.sleep(50);
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                conectado = false;
                if (!activo) return;
                System.err.println("Publicador: pendiente de reintento (" + e.getClass().getSimpleName() + ")");
                try { Thread.sleep(1000); } catch (InterruptedException i) { return; }
            }
        }
    }

    private void publicar(Channel canal, List<Map.Entry<String, String>> lote) throws Exception {
        devueltos.set(false);
        for (var mensaje : lote) {
            var propiedades = new AMQP.BasicProperties.Builder()
                    .messageId(mensaje.getKey())
                    .deliveryMode(2)                     // persistente
                    .contentType("application/json")
                    .build();
            canal.basicPublish(TopologiaMensajeria.EXCHANGE, TopologiaMensajeria.RUTA, true, propiedades,
                    mensaje.getValue().getBytes(StandardCharsets.UTF_8));
        }
        canal.waitForConfirmsOrDie(5000);                // si no confirma, la transaccion se devuelve
        if (devueltos.get()) throw new java.io.IOException("El broker devolvio eventos sin ruta");
    }

    @Override
    public void close() {
        activo = false;
        hilo.interrupt();
        try { hilo.join(3000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        repositorio.close();
    }
}
