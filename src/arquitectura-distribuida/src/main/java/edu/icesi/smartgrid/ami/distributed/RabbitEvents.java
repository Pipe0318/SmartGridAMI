package edu.icesi.smartgrid.ami.distributed;

import com.rabbitmq.client.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** C4 outbox -> RabbitMQ durable exchange/queues -> C7 transactional inbox. */
public final class RabbitEvents implements AutoCloseable {
    public static final String EXCHANGE="ami.estado", QUEUE="cod.actualizaciones", DLQ="cod.actualizaciones.dlq", RETRY="cod.actualizaciones.retry";
    private final Connection connection;
    private final Channel channel;
    private final AtomicBoolean returned=new AtomicBoolean();
    public RabbitEvents() throws Exception {
        String uri=Config.env("AMI_AMQP_URI","");
        if(uri.isBlank()) throw new IllegalArgumentException("Falta AMI_AMQP_URI");
        var factory=new ConnectionFactory();factory.setUri(uri);factory.setAutomaticRecoveryEnabled(false);factory.setConnectionTimeout(5000);factory.setRequestedHeartbeat(10);
        connection=factory.newConnection("SmartGrid-P4");channel=connection.createChannel();
        channel.exchangeDeclare(EXCHANGE,"topic",true);
        channel.exchangeDeclare(EXCHANGE+".dlx","direct",true);
        channel.queueDeclare(DLQ,true,false,false,Map.of("x-queue-type","quorum"));
        channel.queueBind(DLQ,EXCHANGE+".dlx",DLQ);
        channel.queueDeclare(QUEUE,true,false,false,Map.of("x-queue-type","quorum","x-dead-letter-exchange",EXCHANGE+".dlx","x-dead-letter-routing-key",DLQ));
        channel.queueBind(QUEUE,EXCHANGE,"state.persisted");
        channel.queueDeclare(RETRY,true,false,false,Map.of("x-message-ttl",2000,"x-dead-letter-exchange",EXCHANGE,"x-dead-letter-routing-key","state.persisted","x-queue-type","quorum"));
        channel.confirmSelect();channel.addReturnListener((ReturnCallback) message -> returned.set(true));
    }
    public synchronized void publish(String id,String payload) throws Exception { publish(EXCHANGE,"state.persisted",id,payload.getBytes(StandardCharsets.UTF_8),Map.of()); }
    public synchronized void publish(String exchange,String key,String id,byte[] body,Map<String,Object> headers) throws Exception {
        returned.set(false);
        var properties=new AMQP.BasicProperties.Builder().messageId(id).deliveryMode(2).contentType("application/json").headers(headers).build();
        channel.basicPublish(exchange,key,true,properties,body);channel.waitForConfirmsOrDie(5000);
        if(returned.get()) throw new java.io.IOException("Evento sin ruta confirmada");
    }
    public void consume(Store store) throws Exception {
        channel.basicQos(16);
        channel.basicConsume(QUEUE,false,(tag,message)->{
            long delivery=message.getEnvelope().getDeliveryTag();
            String id=message.getProperties().getMessageId();
            try {
                if(id==null || message.getBody().length>131072) throw new IllegalArgumentException("Evento invalido");
                store.consumeEvent(id,new String(message.getBody(),StandardCharsets.UTF_8));
                channel.basicAck(delivery,false); // Only after inbox/state/notification commit.
            } catch(Exception failure) {
                var headers=new HashMap<String,Object>();if(message.getProperties().getHeaders()!=null)headers.putAll(message.getProperties().getHeaders());
                int attempt=headers.get("x-p4-attempt") instanceof Number n?n.intValue():0;
                headers.put("x-p4-attempt",attempt+1);headers.put("x-p4-error",failure.getClass().getSimpleName());
                boolean dead=failure instanceof IllegalArgumentException || attempt+1>=Integer.parseInt(Config.env("AMI_EVENT_MAX_ATTEMPTS","5"));
                try {
                    publish(dead?EXCHANGE+".dlx":"",dead?DLQ:RETRY,id==null?"invalid":id,message.getBody(),headers);
                    channel.basicAck(delivery,false); // Retry/DLQ is durable before releasing original.
                } catch(Exception publication) {
                    try { connection.abort(); } catch(Exception ignored) { }
                }
            }
        },tag -> { });
        while(connection.isOpen() && channel.isOpen()) Thread.sleep(250);
    }
    public static void run(Store store,boolean consumer) throws Exception {
        while(!Thread.currentThread().isInterrupted()) {
            try(var messaging=new RabbitEvents()) {
                if(consumer) messaging.consume(store);
                else while(messaging.connection.isOpen() && messaging.channel.isOpen()) { if(!store.relayOne(messaging::publish))Thread.sleep(200); }
            } catch(InterruptedException e) { Thread.currentThread().interrupt(); return; }
            catch(Exception failure) { System.err.println("Mensajeria no disponible: "+failure.getClass().getSimpleName());Thread.sleep(1000); }
        }
    }
    public long ready(String queue) throws Exception { return channel.queueDeclarePassive(queue).getMessageCount(); }
    @Override public void close() { try{connection.close();}catch(Exception ignored){ } }
}
