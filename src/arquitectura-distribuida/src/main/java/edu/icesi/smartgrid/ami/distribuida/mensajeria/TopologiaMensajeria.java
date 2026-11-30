package edu.icesi.smartgrid.ami.distribuida.mensajeria;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import edu.icesi.smartgrid.ami.comun.Entorno;
import java.io.IOException;
import java.util.Map;

/**
 * "Configuracion de distribucion de mensajes" del servidor de mensajeria (N12):
 * exchange ami.estado -> cola cod.actualizaciones, con reintento diferido y cola de errores.
 * La declaran igual el publicador y el consumidor, asi no importa quien arranque primero.
 */
public final class TopologiaMensajeria {
    public static final String EXCHANGE = "ami.estado";
    public static final String RUTA = "estado.persistido";
    public static final String COLA = "cod.actualizaciones";
    public static final String COLA_REINTENTO = "cod.actualizaciones.reintento";
    public static final String COLA_ERRORES = "cod.actualizaciones.dlq";
    public static final String EXCHANGE_ERRORES = "ami.estado.dlx";

    private TopologiaMensajeria() { }

    public static Connection conectar(String nombre) throws Exception {
        var fabrica = new ConnectionFactory();
        fabrica.setUri(Entorno.texto("AMI_AMQP_URI", "amqp://guest:guest@127.0.0.1:5672/%2f"));
        fabrica.setAutomaticRecoveryEnabled(false);   // la reconexion la maneja cada componente
        fabrica.setConnectionTimeout(5000);
        fabrica.setRequestedHeartbeat(10);
        return fabrica.newConnection(nombre);
    }

    public static void declarar(Channel canal) throws IOException {
        canal.exchangeDeclare(EXCHANGE, "topic", true);
        canal.exchangeDeclare(EXCHANGE_ERRORES, "direct", true);
        // colas quorum: durables y replicables
        canal.queueDeclare(COLA_ERRORES, true, false, false, Map.of("x-queue-type", "quorum"));
        canal.queueBind(COLA_ERRORES, EXCHANGE_ERRORES, COLA_ERRORES);
        canal.queueDeclare(COLA, true, false, false, Map.of("x-queue-type", "quorum",
                "x-dead-letter-exchange", EXCHANGE_ERRORES, "x-dead-letter-routing-key", COLA_ERRORES));
        canal.queueBind(COLA, EXCHANGE, RUTA);
        // un mensaje en reintento espera 2 s y vuelve solo a la cola principal
        canal.queueDeclare(COLA_REINTENTO, true, false, false, Map.of("x-queue-type", "quorum",
                "x-message-ttl", 2000, "x-dead-letter-exchange", EXCHANGE, "x-dead-letter-routing-key", RUTA));
    }
}
