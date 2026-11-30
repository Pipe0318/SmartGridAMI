package edu.icesi.smartgrid.ami.distributed;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/** Read-only demo boundary. The durable notification log is the source of SSE replay. */
public final class DashboardApi implements AutoCloseable {
    private final Store store;
    private final Config config;
    private final Semaphore streams = new Semaphore(32);
    private HttpServer server;
    private java.util.concurrent.ExecutorService executor;
    public DashboardApi(Store store, Config config) { this.store = store; this.config = config; }
    public synchronized void run() throws Exception {
        if (server != null) throw new IllegalStateException("API ya iniciada");
        server = HttpServer.create(new InetSocketAddress(Config.env("AMI_HTTP_HOST", "127.0.0.1"), config.dashboardPort()), 64);
        executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        server.createContext("/api/v1/", this::handle);
        Runtime.getRuntime().addShutdownHook(new Thread(this::close));
        server.start(); System.out.println("API de notificaciones iniciada");
    }
    public synchronized int port() {
        if (server == null) throw new IllegalStateException("API no iniciada");
        return server.getAddress().getPort();
    }
    @Override public synchronized void close() {
        if (server != null) { server.stop(1); server = null; }
        if (executor != null) { executor.shutdownNow(); executor = null; }
    }
    private static void json(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] bytes = Json.write(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
    private void handle(HttpExchange exchange) throws IOException {
        try {
            String origin = exchange.getRequestHeaders().getFirst("Origin");
            String allowed = Config.env("AMI_DASHBOARD_ORIGIN", "http://127.0.0.1:5173");
            if (origin != null) {
                if (!origin.equals(allowed)) { json(exchange, 403, Map.of("error", "ORIGIN_DENIED")); return; }
                exchange.getResponseHeaders().set("Access-Control-Allow-Origin", allowed);
                exchange.getResponseHeaders().set("Vary", "Origin");
            }
            if (!exchange.getRequestMethod().equals("GET")) { json(exchange, 405, Map.of("error", "GET_REQUIRED")); return; }
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/api/v1/health")) {
                try (var db = store.open(); var statement = db.createStatement()) { statement.execute("SELECT 1 FROM p4_jobs LIMIT 1"); }
                json(exchange, 200, Map.of("status", "READY"));
            } else if (path.equals("/api/v1/snapshot")) {
                json(exchange,200,store.snapshot());
            } else if (path.startsWith("/api/v1/messages/")) {
                var result = store.message(path.substring("/api/v1/messages/".length()));
                json(exchange, result.get("status").equals("NOT_FOUND") ? 404 : 200, result);
            } else if (path.startsWith("/api/v1/runs/")) {
                var result = store.annual(path.substring("/api/v1/runs/".length()));
                json(exchange, result.get("status").equals("NOT_FOUND") ? 404 : 200, result);
            } else if (path.equals("/api/v1/events") || path.equals("/api/v1/stream")) {
                long after = cursor(exchange);
                if (path.endsWith("stream")) stream(exchange, after);
                else json(exchange, 200, store.events(after));
            } else json(exchange, 404, Map.of("error", "NOT_FOUND"));
        } catch (IllegalArgumentException e) { json(exchange, 400, Map.of("error", "INVALID_REQUEST")); }
        catch (Exception e) {
            if (exchange.getResponseCode() == -1) json(exchange, 503, Map.of("error", "DEPENDENCY_UNAVAILABLE"));
        } finally { exchange.close(); }
    }
    private static long cursor(HttpExchange exchange) {
        String value = exchange.getRequestHeaders().getFirst("Last-Event-ID");
        if (value == null) {
            value = "0";
            String query = exchange.getRequestURI().getRawQuery();
            if (query != null) for (String pair : query.split("&")) {
                String[] fields = pair.split("=", 2);
                if (fields[0].equals("after") && fields.length == 2) value = URLDecoder.decode(fields[1], StandardCharsets.UTF_8);
            }
        }
        long cursor = Long.parseLong(value);
        if (cursor < 0) throw new IllegalArgumentException("Cursor invalido");
        return cursor;
    }
    private void stream(HttpExchange exchange, long after) throws Exception {
        if (!streams.tryAcquire()) { json(exchange, 429, Map.of("error", "TOO_MANY_STREAMS")); return; }
        try {
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, 0);
            var output = exchange.getResponseBody();
            // Bounded session; EventSource reconnects using Last-Event-ID, without in-memory queues.
            long until = System.nanoTime() + java.time.Duration.ofMinutes(2).toNanos();
            while (System.nanoTime() < until) {
                for (var event : store.events(after)) {
                    output.write(("id: " + event.get("cursor") + "\nevent: grid-event\ndata: " + Json.write(event) + "\n\n").getBytes(StandardCharsets.UTF_8));
                    after = ((Number) event.get("cursor")).longValue();
                }
                output.write(": heartbeat\n\n".getBytes(StandardCharsets.UTF_8)); output.flush(); Thread.sleep(1000);
            }
        } finally { streams.release(); }
    }
}
