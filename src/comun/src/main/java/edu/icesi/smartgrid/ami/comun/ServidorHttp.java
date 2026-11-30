package edu.icesi.smartgrid.ami.comun;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Servidor REST pequeno sobre el HttpServer del JDK. El TLS (HTTPS) lo pone el gateway Caddy. */
public final class ServidorHttp implements AutoCloseable {
    /** Peticion ya interpretada. resto = lo que sigue despues de la ruta registrada. */
    public record Peticion(String metodo, String resto, Map<String, String> consulta, String token, JsonNode cuerpo) {
        public String parametro(String nombre, String porDefecto) { return consulta.getOrDefault(nombre, porDefecto); }
    }

    public record Respuesta(int codigo, String tipo, byte[] cuerpo) {
        public static Respuesta json(Object valor) { return json(200, valor); }
        public static Respuesta json(int codigo, Object valor) {
            return new Respuesta(codigo, "application/json; charset=utf-8",
                    Json.escribir(valor).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** El usuario esta identificado pero su rol no alcanza. */
    public static final class Prohibido extends RuntimeException {
        public Prohibido(String mensaje) { super(mensaje); }
    }

    @FunctionalInterface public interface Manejador { Respuesta atender(Peticion p) throws Exception; }

    private record Ruta(String metodo, String camino, Manejador manejador) { }

    private final List<Ruta> rutas = new ArrayList<>();
    private HttpServer servidor;
    private ExecutorService hilos;

    public ServidorHttp ruta(String metodo, String camino, Manejador manejador) {
        rutas.add(new Ruta(metodo, camino, manejador));
        return this;
    }

    public ServidorHttp iniciar(String host, int puerto) throws IOException {
        // la ruta mas especifica gana
        rutas.sort((a, b) -> b.camino().length() - a.camino().length());
        servidor = HttpServer.create(new InetSocketAddress(host, puerto), 512);
        hilos = Executors.newVirtualThreadPerTaskExecutor();
        servidor.setExecutor(hilos);
        servidor.createContext("/", this::atender);
        servidor.start();
        System.out.println("HTTP escuchando en " + host + ":" + puerto());
        return this;
    }

    public int puerto() { return servidor.getAddress().getPort(); }

    private void atender(HttpExchange x) {
        try (x) {
            Respuesta r = resolver(x);
            x.getResponseHeaders().set("Content-Type", r.tipo());
            x.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            x.getResponseHeaders().set("Cache-Control", "no-store");
            x.sendResponseHeaders(r.codigo(), r.cuerpo().length == 0 ? -1 : r.cuerpo().length);
            if (r.cuerpo().length > 0) x.getResponseBody().write(r.cuerpo());
        } catch (IOException e) {
            // el cliente corto la conexion
        }
    }

    private Respuesta resolver(HttpExchange x) {
        try {
            String metodo = x.getRequestMethod();
            String camino = x.getRequestURI().getPath();
            for (var ruta : rutas) {
                boolean prefijo = ruta.camino().endsWith("/");
                if (!ruta.metodo().equals(metodo)
                        || !(prefijo ? camino.startsWith(ruta.camino()) : camino.equals(ruta.camino()))) continue;
                var consulta = new LinkedHashMap<String, String>();
                String crudo = x.getRequestURI().getRawQuery();
                if (crudo != null) for (String par : crudo.split("&")) {
                    String[] kv = par.split("=", 2);
                    consulta.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                            kv.length == 2 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
                }
                String cabecera = x.getRequestHeaders().getFirst("Authorization");
                String token = cabecera != null && cabecera.startsWith("Bearer ") ? cabecera.substring(7) : "";
                byte[] bytes = x.getRequestBody().readNBytes(65_537);
                if (bytes.length > 65_536) return error(413, "Cuerpo demasiado grande");
                JsonNode cuerpo = bytes.length == 0 ? Json.MAPPER.createObjectNode()
                        : Json.leer(new String(bytes, StandardCharsets.UTF_8));
                return ruta.manejador().atender(new Peticion(metodo,
                        camino.substring(ruta.camino().length()), consulta, token, cuerpo));
            }
            return error(404, "No existe");
        } catch (SecurityException e) { return error(401, e.getMessage()); }
        catch (Prohibido e) { return error(403, e.getMessage()); }
        catch (NoSuchElementException e) { return error(404, e.getMessage()); }
        catch (IllegalArgumentException e) { return error(400, e.getMessage()); }
        catch (IllegalStateException e) { return error(409, e.getMessage()); }
        catch (Exception e) {
            System.err.println("HTTP " + x.getRequestURI().getPath() + ": " + e);
            return error(503, "Servicio no disponible");
        }
    }

    private static Respuesta error(int codigo, String mensaje) {
        return Respuesta.json(codigo, Map.of("error", String.valueOf(mensaje)));
    }

    @Override
    public void close() {
        if (servidor != null) servidor.stop(0);
        if (hilos != null) hilos.shutdownNow();
    }
}
