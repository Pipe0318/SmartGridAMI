package edu.icesi.smartgrid.ami.distributed;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** C7 Observer endpoint. TLS is terminated by the HTTPS/WSS gateway. */
public final class DashboardWebSocket extends WebSocketServer implements AutoCloseable {
    private final Store store;
    private final ConcurrentMap<WebSocket,Session> sessions=new ConcurrentHashMap<>();
    private final ScheduledExecutorService polling=Executors.newSingleThreadScheduledExecutor();
    private static final class Session {
        long cursor;
        final Deque<Long> pending=new ArrayDeque<>();
        Session(long cursor){this.cursor=cursor;}
    }
    public DashboardWebSocket(Store store){
        super(new InetSocketAddress(Config.env("AMI_WS_HOST","127.0.0.1"),Integer.parseInt(Config.env("AMI_WS_PORT","8081"))),2);
        this.store=store;setConnectionLostTimeout(15);setReuseAddr(true);
    }
    @Override public void onOpen(WebSocket socket,ClientHandshake handshake){
        if(sessions.size()>=32 || !handshake.getFieldValue("Origin").equals(Config.env("AMI_DASHBOARD_ORIGIN","http://127.0.0.1:5173"))){socket.close(1008,"Origin/capacidad");return;}
        try{
            URI uri=URI.create(handshake.getResourceDescriptor());if(!uri.getPath().equals("/ws"))throw new IllegalArgumentException();
            Long after=null;
            if(uri.getRawQuery()!=null)for(String pair:uri.getRawQuery().split("&")){String[] fields=pair.split("=",2);if(fields.length==2&&fields[0].equals("after"))after=Long.parseLong(fields[1]);}
            if(after!=null&&after<0)throw new IllegalArgumentException();
            Session session;
            if(after==null){
                var snapshot=store.snapshot();long cursor=Long.parseLong((String)snapshot.get("cursor"));session=new Session(cursor);session.pending.add(cursor);
                socket.send(Json.write(Map.of("type","snapshot","cursor",Long.toString(cursor),"data",snapshot)));
            }else session=new Session(after);
            sessions.put(socket,session);
        }catch(Exception e){socket.close(1008,"Solicitud invalida");}
    }
    @Override public void onMessage(WebSocket socket,String text){
        Session session=sessions.get(socket);if(session==null)return;
        try{
            if(text.length()>512)throw new IllegalArgumentException();var frame=Json.read(text);
            if(!Json.text(frame,"type").equals("ack"))throw new IllegalArgumentException();long cursor=Long.parseLong(Json.text(frame,"cursor"));
            synchronized(session){if(cursor<0||cursor>session.cursor)throw new IllegalArgumentException();while(!session.pending.isEmpty()&&session.pending.peekFirst()<=cursor)session.pending.removeFirst();}
        }catch(Exception e){socket.close(1008,"ACK invalido");}
    }
    @Override public void onClose(WebSocket socket,int code,String reason,boolean remote){sessions.remove(socket);}
    @Override public void onError(WebSocket socket,Exception error){if(socket!=null){sessions.remove(socket);socket.close(1011,"Conexion interrumpida");}else System.err.println("WebSocket: "+error.getClass().getSimpleName());}
    @Override public void onStart(){polling.scheduleWithFixedDelay(this::publish,100,200,TimeUnit.MILLISECONDS);System.out.println("C7 WebSocket iniciado");}
    private void publish(){
        for(var entry:sessions.entrySet()){
            var socket=entry.getKey();var session=entry.getValue();
            synchronized(session){
                if(!socket.isOpen()||session.pending.size()>=16||socket.hasBufferedData())continue;
                try{
                    for(var event:store.events(session.cursor)){
                        if(session.pending.size()>=16)break;
                        long cursor=((Number)event.get("cursor")).longValue();
                        socket.send(Json.write(Map.of("type","event","cursor",Long.toString(cursor),"data",event)));
                        session.cursor=cursor;session.pending.add(cursor);
                    }
                }catch(Exception failure){socket.close(1011,"Estado temporalmente no disponible");}
            }
        }
    }
    @Override public void close(){polling.shutdownNow();try{stop(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
