package edu.icesi.smartgrid.ami.simulador;

import edu.icesi.smartgrid.ami.comun.Json;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Operadores contra la linea base: como el monolito no empuja cambios, cada pantalla consulta
 * /api/eventos cada 2 segundos. Es el contraste contra el Observer de la distribuida.
 */
public final class OperadoresSondeo implements AutoCloseable {
    private static final int PERIODO_MS = 2000;

    private final List<Thread> hilos = new ArrayList<>();
    private final Percentiles latencia = new Percentiles();
    private final AtomicLong recibidas = new AtomicLong();
    private final Set<String> alarmasVistas = ConcurrentHashMap.newKeySet();
    private volatile boolean activo = true;
    private volatile long ultimaNovedad = System.currentTimeMillis();

    public static OperadoresSondeo iniciar(String url, int cuantos, Map<String, Long> envios) {
        var grupo = new OperadoresSondeo();
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        for (int i = 0; i < cuantos; i++) {
            int desfase = i * PERIODO_MS / cuantos;
            grupo.hilos.add(Thread.ofVirtual().start(() -> {
                var vistas = new HashSet<String>();
                try {
                    Thread.sleep(desfase);
                    while (grupo.activo) {
                        try {
                            var respuesta = http.send(HttpRequest.newBuilder(URI.create(url + "/api/eventos"))
                                    .timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
                            long ahora = System.nanoTime();
                            if (respuesta.statusCode() == 200) {
                                for (var evento : Json.leer(respuesta.body())) {
                                    String id = evento.path("id_mensaje").asText();
                                    Long enviado = envios.get(id);
                                    if (enviado != null && vistas.add(id)) {
                                        grupo.latencia.agregar((ahora - enviado) / 1e6);
                                        grupo.alarmasVistas.add(id);
                                        grupo.recibidas.incrementAndGet();
                                        grupo.ultimaNovedad = System.currentTimeMillis();
                                    }
                                }
                            }
                        } catch (java.io.IOException e) {
                            // el monolito no respondio: se intenta en el siguiente ciclo
                        }
                        Thread.sleep(PERIODO_MS);
                    }
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }));
        }
        return grupo;
    }

    public void esperarSilencio(int maximoSegundos) throws InterruptedException {
        for (int i = 0; i < maximoSegundos && System.currentTimeMillis() - ultimaNovedad < 4000; i++) Thread.sleep(1000);
    }

    public Map<String, Object> resumen(long criticos) {
        var salida = new LinkedHashMap<String, Object>();
        salida.put("operadores", hilos.size());
        salida.put("modo", "sondeo cada " + PERIODO_MS + " ms");
        salida.put("notificacionesRecibidas", recibidas.get());
        salida.put("alarmasDistintasVistas", alarmasVistas.size());
        salida.put("alarmasEnviadas", criticos);
        salida.put("latencia", latencia.resumen());
        salida.put("fraccionBajo2s", latencia.fraccionBajo(2000));
        return salida;
    }

    @Override
    public void close() {
        activo = false;
        hilos.forEach(Thread::interrupt);
    }
}
