package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import java.net.InetSocketAddress;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

/**
 * IActualizacionesMapa hacia C14 por WSS (el TLS lo termina el gateway Caddy).
 * Cada conexion autenticada se registra en C7 como un observador con su propio alcance.
 */
public final class CanalActualizacionesMapa extends WebSocketServer {
    private static final int MAX_CLIENTES = 200;

    private final C7MonitorGeorreferenciado monitor;
    private final IValidacionSesionLocal sesiones;
    private final IConsultaAsignaciones asignaciones;
    private final Map<WebSocket, ObservadorRed> conectados = new ConcurrentHashMap<>();
    private final AtomicLong cerradosPorLentos = new AtomicLong();

    public CanalActualizacionesMapa(InetSocketAddress direccion, C7MonitorGeorreferenciado monitor,
            IValidacionSesionLocal sesiones, IConsultaAsignaciones asignaciones) {
        super(direccion, 4);
        this.monitor = monitor;
        this.sesiones = sesiones;
        this.asignaciones = asignaciones;
        setReuseAddr(true);
        setConnectionLostTimeout(20);
    }

    @Override
    public void onOpen(WebSocket socket, ClientHandshake saludo) {
        if (getConnections().size() > MAX_CLIENTES) socket.close(1013, "Demasiados clientes");
    }

    /** El primer mensaje es la autenticacion; el token no viaja en la URL para que no quede en los logs. */
    @Override
    public void onMessage(WebSocket socket, String texto) {
        if (conectados.containsKey(socket)) return;
        try {
            if (texto.length() > 4096) throw new IllegalArgumentException("Mensaje demasiado largo");
            var mensaje = Json.leer(texto);
            if (!mensaje.path("tipo").asText().equals("auth")) throw new IllegalArgumentException("Falta autenticar");
            TokenSesion sesion = sesiones.validarSesion(mensaje.path("token").asText());
            Set<String> visibles = asignaciones.transformadoresVisibles(sesion);
            var observador = new ObservadorRed() {
                @Override public boolean interesadoEn(String transformadorId) { return visibles.contains(transformadorId); }

                @Override public void notificar(String json) {
                    if (!socket.isOpen()) return;
                    // un navegador que no da abasto se desconecta y al volver pide la foto completa
                    if (socket.hasBufferedData() && ((org.java_websocket.WebSocketImpl) socket).outQueue.size() > 500) {
                        cerradosPorLentos.incrementAndGet();
                        socket.close(1013, "Cliente lento, resincronizar");
                        return;
                    }
                    socket.send(json);
                }
            };
            conectados.put(socket, observador);
            monitor.suscribir(observador);   // primero suscribir y luego la foto: asi no se pierde nada en medio
            socket.send(Json.escribir(Map.of("tipo", "foto", "datos", monitor.mapa(visibles))));
        } catch (SecurityException | ServidorHttp.Prohibido e) {
            socket.close(1008, "No autorizado");
        } catch (IllegalArgumentException e) {
            socket.close(1008, "Solicitud invalida");
        } catch (SQLException e) {
            socket.close(1011, "Servicio no disponible");
        }
    }

    @Override
    public void onClose(WebSocket socket, int codigo, String motivo, boolean remoto) {
        var observador = conectados.remove(socket);
        if (observador != null) monitor.retirar(observador);
    }

    @Override
    public void onError(WebSocket socket, Exception error) {
        if (socket == null) System.err.println("WebSocket: " + error);
    }

    @Override
    public void onStart() { System.out.println("IActualizacionesMapa (WebSocket) en el puerto " + getPort()); }

    public long cerradosPorLentos() { return cerradosPorLentos.get(); }
}
