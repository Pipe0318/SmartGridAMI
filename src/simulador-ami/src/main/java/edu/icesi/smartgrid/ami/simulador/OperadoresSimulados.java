package edu.icesi.smartgrid.ami.simulador;

import edu.icesi.smartgrid.ami.comun.Json;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

/**
 * Los 30 ingenieros operadores del COD conectados al mapa (R9). Mide cuanto tarda en llegar a cada
 * pantalla una alarma desde que el medidor la envio.
 */
public final class OperadoresSimulados implements AutoCloseable {
    private final List<WebSocketClient> clientes = new ArrayList<>();
    private final Percentiles latencia = new Percentiles();
    private final AtomicLong recibidas = new AtomicLong();
    private final Set<String> alarmasVistas = ConcurrentHashMap.newKeySet();

    public static OperadoresSimulados conectar(String urlHttp, String urlWs, String clave, int cuantos,
            Map<String, Long> envios) throws Exception {
        var grupo = new OperadoresSimulados();
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        var listos = new CountDownLatch(cuantos);
        for (int i = 1; i <= cuantos; i++) {
            String cuerpo = Json.escribir(Map.of("usuario", String.format("op%02d", i), "clave", clave));
            var respuesta = http.send(HttpRequest.newBuilder(URI.create(urlHttp + "/api/auth/login"))
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.ofString());
            if (respuesta.statusCode() != 200)
                throw new IllegalStateException("No se pudo iniciar sesion del operador " + i + ": " + respuesta.body());
            String token = Json.leer(respuesta.body()).path("token").asText();
            var cliente = new WebSocketClient(URI.create(urlWs)) {
                @Override public void onOpen(ServerHandshake saludo) {
                    send(Json.escribir(Map.of("tipo", "auth", "token", token)));
                }

                @Override public void onMessage(String texto) {
                    long ahora = System.nanoTime();
                    var mensaje = Json.leer(texto);
                    if (mensaje.path("tipo").asText().equals("foto")) {
                        listos.countDown();
                        return;
                    }
                    grupo.recibidas.incrementAndGet();
                    String id = mensaje.path("idEvento").asText();
                    Long enviado = envios.get(id);
                    if (enviado != null) {
                        grupo.latencia.agregar((ahora - enviado) / 1e6);
                        grupo.alarmasVistas.add(id);
                    }
                }

                @Override public void onClose(int codigo, String motivo, boolean remoto) { }

                @Override public void onError(Exception e) { System.err.println("Operador: " + e.getMessage()); }
            };
            cliente.connect();
            grupo.clientes.add(cliente);
        }
        if (!listos.await(30, TimeUnit.SECONDS))
            throw new IllegalStateException("No todos los operadores recibieron la foto inicial");
        return grupo;
    }

    /** Espera a que dejen de llegar notificaciones (maximo los segundos indicados). */
    public void esperarSilencio(int maximoSegundos) throws InterruptedException {
        long antes = -1;
        for (int i = 0; i < maximoSegundos && recibidas.get() != antes; i += 2) {
            antes = recibidas.get();
            Thread.sleep(2000);
        }
    }

    public Map<String, Object> resumen(long criticos) {
        var salida = new LinkedHashMap<String, Object>();
        salida.put("operadores", clientes.size());
        salida.put("notificacionesRecibidas", recibidas.get());
        salida.put("alarmasDistintasVistas", alarmasVistas.size());
        salida.put("alarmasEnviadas", criticos);
        salida.put("latencia", latencia.resumen());
        salida.put("fraccionBajo2s", latencia.fraccionBajo(2000));
        return salida;
    }

    @Override
    public void close() { clientes.forEach(WebSocketClient::close); }
}
