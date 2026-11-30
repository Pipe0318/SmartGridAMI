package edu.icesi.smartgrid.ami.simulador;

import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/** Terminales portatiles de cuadrilla enviando reportes parametrizados por REST, todas a la vez. */
public final class TerminalesCampo {
    private static final String[] TIPOS = {"FUSIBLE_PRIMARIO_FUNDIDO", "ACEITE_DIELECTRICO_DEGRADADO",
            "ACOMETIDA_ADULTERADA", "TRANSFORMADOR_SOBRECARGADO"};

    private TerminalesCampo() { }

    /**
     * @param urlLogin servidor que da la sesion; vacio para el monolito, que no pide token
     * @param urlCampo servidor que recibe los reportes
     */
    public static Map<String, Object> ejecutar(String urlLogin, String urlCampo, String clave, int terminales,
            int reportesPorTerminal, TopologiaRed red, String corrida) throws Exception {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        var latencia = new Percentiles();
        var aceptados = new AtomicLong();
        var fallidos = new AtomicLong();
        try (var hilos = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int t = 1; t <= terminales; t++) {
                int numero = t;
                String usuario = String.format("cuad%02d", (t - 1) % 5 + 1);
                hilos.submit(() -> {
                    String token = urlLogin.isEmpty() ? "" : iniciarSesion(http, urlLogin, usuario, clave);
                    var azar = new Random(numero);
                    for (int i = 0; i < reportesPorTerminal; i++) {
                        var transformador = red.transformadores().get(azar.nextInt(red.transformadores().size()));
                        String cuerpo = Json.escribir(Map.of("idMensaje", corrida + "-rep-" + numero + "-" + i,
                                "tecnicoId", usuario, "transformadorId", transformador.id(),
                                "tipoEvento", TIPOS[azar.nextInt(TIPOS.length)], "observacion", "reporte simulado"));
                        var peticion = HttpRequest.newBuilder(URI.create(urlCampo + "/api/campo/reportes"))
                                .timeout(Duration.ofSeconds(20))
                                .POST(HttpRequest.BodyPublishers.ofString(cuerpo));
                        if (!token.isEmpty()) peticion.header("Authorization", "Bearer " + token);
                        long antes = System.nanoTime();
                        var respuesta = http.send(peticion.build(), HttpResponse.BodyHandlers.ofString());
                        latencia.agregar((System.nanoTime() - antes) / 1e6);
                        if (respuesta.statusCode() == 201) aceptados.incrementAndGet();
                        else fallidos.incrementAndGet();
                    }
                    return null;
                });
            }
        }
        var salida = new LinkedHashMap<String, Object>();
        salida.put("terminales", terminales);
        salida.put("enviados", (long) terminales * reportesPorTerminal);
        salida.put("aceptados", aceptados.get());
        salida.put("fallidos", fallidos.get());
        salida.put("latencia", latencia.resumen());
        return salida;
    }

    private static String iniciarSesion(HttpClient http, String url, String usuario, String clave) throws Exception {
        var respuesta = http.send(HttpRequest.newBuilder(URI.create(url + "/api/auth/login"))
                        .POST(HttpRequest.BodyPublishers.ofString(Json.escribir(Map.of("usuario", usuario, "clave", clave))))
                        .build(), HttpResponse.BodyHandlers.ofString());
        if (respuesta.statusCode() != 200) throw new IllegalStateException("Login de cuadrilla fallido: " + respuesta.body());
        return Json.leer(respuesta.body()).path("token").asText();
    }
}
