package edu.icesi.smartgrid.ami.distributed;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.*;

public final class Worker {
    private final Store store;
    private final Config config;
    private final AnnualEngine annual;
    private final Properties catalog = new Properties();
    public Worker(Store store, Config config, AnnualEngine annual) throws Exception {
        this.store = store; this.config = config; this.annual = annual;
        String path = Config.env("AMI_EVENT_CATALOG", "");
        try (var in = path.isBlank() ? Worker.class.getResourceAsStream("/events-demo.properties") : java.nio.file.Files.newInputStream(java.nio.file.Path.of(path))) {
            if (in == null) throw new IllegalStateException("Falta catalogo");
            catalog.load(in);
        }
    }
    public void run(String queue) throws Exception {
        if (!queue.equals("realtime") && !queue.equals("annual")) throw new IllegalArgumentException("Cola invalida");
        if (queue.equals("annual") && annual == null) throw new IllegalStateException("Falta adaptador R7 e historico; no se simulan resultados");
        try (var heartbeats = Executors.newSingleThreadScheduledExecutor()) {
            while (!Thread.currentThread().isInterrupted()) {
                Store.Job job;
                try { job = store.claim(queue); }
                catch (java.sql.SQLException e) { System.err.println("Cola no disponible; reintentando"); Thread.sleep(2000); continue; }
                if (job == null) { Thread.sleep(250); continue; }
                var heartbeat = heartbeats.scheduleAtFixedRate(() -> {
                    try { if (!store.renew(job)) System.err.println("Lease perdido; el resultado sera descartado"); }
                    catch (Exception e) { System.err.println("No se pudo renovar lease"); }
                }, Math.max(1, config.leaseSeconds() / 3), Math.max(1, config.leaseSeconds() / 3), TimeUnit.SECONDS);
                try {
                    String result;
                    boolean notify;
                    var envelope = Json.read(job.payload());
                    if (job.kind().equals("ANNUAL")) {
                        result = annual.calculate(Json.write(envelope.get("request")), Json.text(envelope, "circuitId"));
                        Json.read(result); notify = true;
                    } else {
                        var payload = envelope.get("payload");
                        String code = Json.text(payload, job.kind().equals("FIELD") ? "reportKind" : "eventCode");
                        String rule = catalog.getProperty((job.kind().equals("FIELD") ? "field." : "telemetry.") + code);
                        boolean recognized = rule != null;
                        String[] classification = recognized ? rule.split("\\|", -1) : new String[]{"UNCLASSIFIED", "", "UNKNOWN"};
                        result = Json.write(Map.of("messageId", job.id(), "runId", job.run(), "kind", job.kind(),
                                "payload", payload, "recognized", recognized, "category", classification[0],
                                "priority", classification.length > 1 ? classification[1] : "", "policy", "DEMO_PENDING_APPROVAL"));
                        notify = job.kind().equals("FIELD") || !code.equals("NORMAL");
                    }
                    if (!store.complete(job, result, notify)) System.err.println("Resultado descartado por fencing");
                } catch (Exception e) {
                    boolean permanent = e instanceof IllegalArgumentException;
                    try { store.fail(job, permanent, permanent ? "INVALID_JOB" : "PROCESSING_FAILURE"); }
                    catch (Exception ignored) { System.err.println("No se pudo registrar fallo; el lease permitira recuperar el trabajo"); }
                    System.err.println("Worker: " + e.getClass().getSimpleName());
                } finally { heartbeat.cancel(false); }
            }
        }
    }
}
