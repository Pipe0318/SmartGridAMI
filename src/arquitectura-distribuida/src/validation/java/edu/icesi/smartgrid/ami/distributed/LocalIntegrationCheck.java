package edu.icesi.smartgrid.ami.distributed;

import ami.p4v1.*;
import edu.icesi.smartgrid.ami.analitica.r7.*;
import edu.icesi.smartgrid.ami.distributed.r7.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Real PostgreSQL and Ice, isolated local DB only. No load benchmark or baseline substitute. */
public final class LocalIntegrationCheck {
    private static int checks;
    private static final List<Process> CHILDREN = new ArrayList<>();
    private static String coordinatorProxy;
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++; System.out.println("OK " + message);
    }
    @FunctionalInterface interface Action { void run() throws Exception; }
    private static void rejects(Action action, String message) throws Exception {
        try { action.run(); } catch (IllegalArgumentException expected) { check(true, message); return; }
        throw new AssertionError(message);
    }
    private static Process process(String main, String queue, String... args) throws Exception {
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", System.getProperty("java.class.path"), main));
        command.addAll(List.of(args));
        var builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().put("AMI_WORKER_QUEUE", queue);
        if(coordinatorProxy!=null)builder.environment().put("AMI_COORDINATOR_PROXY",coordinatorProxy);
        Path log = Path.of("src/arquitectura-distribuida/target/worker-" + UUID.randomUUID() + ".log");
        builder.redirectOutput(log.toFile());
        Process child = builder.start(); CHILDREN.add(child); return child;
    }
    private static void await(Store store, String id, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (store.message(id).get("status").equals(expected)) return;
            Thread.sleep(100);
        }
        throw new AssertionError("No llego a " + expected + ": " + id + " " + Json.write(store.message(id)));
    }
    public static void main(String[] args) throws Exception {
        if (!Config.env("AMI_VALIDATION_MODE", "").equals("isolated-postgres") || !Config.load().jdbc().startsWith("jdbc:postgresql://127.0.0.1:"))
            throw new IllegalStateException("Solo ejecutar con validate-local.ps1 en su PostgreSQL desechable");
        var config = Config.load(); var store = new Store(config);
        if (args.length == 1 && args[0].equals("crash-after-claim")) {
            if (store.claim("realtime") == null) throw new AssertionError("No habia trabajo para abandonar");
            Runtime.getRuntime().halt(91);
        }
        if(args.length==1&&args[0].equals("crash-after-publish")){
            try(var messaging=new RabbitEvents()){store.relayOne((id,payload)->{messaging.publish(id,payload);Runtime.getRuntime().halt(92);});}
            throw new AssertionError("No habia evento para publicar");
        }
        Path root = Path.of(Config.env("AMI_HISTORICAL_ROOT", ""));
        String annualRequest = MonthlyFixture.create(root);
        Files.writeString(root.resolve("request.json"), annualRequest);
        try {
            sourceChecks(root, annualRequest);
            store.migrate(); store.migrate(); check(true, "migracion repetible");
            try (var db = store.open()) {
                Store.update(db, "INSERT INTO p4_devices VALUES ('S1','T1','SMART_METER'),('FT1',NULL,'FIELD_TERMINAL')");
            }
            AnnualEngine engine = AnnualEngine.load();
            try (var communicator = com.zeroc.Ice.Util.initialize(); var api = new DashboardApi(store,
                    new Config(config.jdbc(), config.user(), config.password(), config.leaseSeconds(), config.maxAttempts(), config.capacity(), 0))) {
                var adapter = communicator.createObjectAdapterWithEndpoints("Validation", "tcp -h 127.0.0.1 -p 0");
                var proxy = IngestionPrx.uncheckedCast(adapter.add(new Ingress(store, engine), com.zeroc.Ice.Util.stringToIdentity("Validation")))
                        .ice_collocationOptimized(false).ice_invocationTimeout(5000);
                coordinatorProxy=adapter.add(new CoordinatorService(store),com.zeroc.Ice.Util.stringToIdentity("ValidationCoordinator")).toString();
                adapter.activate(); api.run();
                var metadata = new Metadata("live-1", "fixture-live", "SMART_METER", 1);
                var payload = new Telemetry("S1", "T1", "2026-01-02 12:00:00", 120, 1, 10, "LAST_GASP");
                Receipt accepted = proxy.receiveTelemetry(payload, metadata);
                check(accepted.status.equals("Accepted") && accepted.acknowledgementLevel.equals("Persisted"), "Ice confirma cola persistida");
                check(store.message("live-1").get("status").equals("QUEUED"), "ACK no se confunde con procesamiento");
                check(proxy.receiveTelemetry(payload, metadata).status.equals("Duplicate"), "reenvio identico no duplica");
                payload.cumulativeKwh = 11;
                check(proxy.receiveTelemetry(payload, metadata).status.equals("Conflict"), "ID con contenido distinto genera conflicto");
                payload.timestamp = "2026-02-30 12:00:00";
                check(proxy.receiveTelemetry(payload, new Metadata("invalid-date", "fixture-live", "SMART_METER", 2)).status.equals("Rejected"), "fecha invalida rechazada");
                var report = new FieldReport("FT1", "TRANSFORMER", "T1", "2026-01-02 12:00:00", "TRANSFORMER_OVERLOADED");
                check(proxy.receiveFieldReport(report, new Metadata("field-1", "fixture-live", "FIELD_TERMINAL", 1)).status.equals("Accepted"), "reporte de campo separado de telemetria");
                Process realtime = process(Main.class.getName(), "realtime", "worker");
                await(store, "live-1", "COMPLETED"); await(store, "field-1", "COMPLETED");
                check(realtime.isAlive(), "worker en proceso independiente confirma resultados");
                check(store.events(0).isEmpty(),"persistencia usa outbox, sin notificar antes de RabbitMQ");
                process(Main.class.getName(),"realtime","events-consumer");
                Process publisherCrash=process(LocalIntegrationCheck.class.getName(),"realtime","crash-after-publish");
                check(publisherCrash.waitFor(10,TimeUnit.SECONDS)&&publisherCrash.exitValue()==92,"publicador cae despues de confirmacion RabbitMQ y antes del commit outbox");
                process(Main.class.getName(),"realtime","outbox");
                long eventsDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
                while(store.events(0).size()<2&&System.nanoTime()<eventsDeadline)Thread.sleep(100);
                var events = store.events(0);
                check(events.size() == 2, "una notificacion por mensaje unico");
                try(var db=store.open();var statement=Store.sql(db,"SELECT COALESCE(SUM(duplicates),0) FROM p4_inbox");var row=statement.executeQuery()){row.next();check(row.getInt(1)>=1,"inbox deduplica republicacion tras caida del publicador");}
                try(var messaging=new RabbitEvents()){
                    messaging.publish(RabbitEvents.EXCHANGE,"state.persisted","bad-event","{".getBytes(java.nio.charset.StandardCharsets.UTF_8),Map.of());
                    long dlqDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
                    while(messaging.ready(RabbitEvents.DLQ)<1&&System.nanoTime()<dlqDeadline)Thread.sleep(100);
                    check(messaging.ready(RabbitEvents.DLQ)==1,"mensaje invalido llega a DLQ persistente");
                }
                long firstCursor = ((Number) events.getFirst().get("cursor")).longValue();
                check(store.events(firstCursor).size() == 1, "replay durable desde cursor");
                HttpClient http = HttpClient.newHttpClient(); String base = "http://127.0.0.1:" + api.port();
                var response = http.send(HttpRequest.newBuilder(URI.create(base + "/api/v1/messages/live-1")).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
                check(response.statusCode() == 200 && Json.read(response.body()).path("status").asText().equals("COMPLETED"), "API consulta procesamiento real");
                var stream = http.send(HttpRequest.newBuilder(URI.create(base + "/api/v1/stream?after=" + firstCursor)).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofInputStream());
                try (var input = new BufferedReader(new InputStreamReader(stream.body()))) {
                    check(stream.statusCode() == 200 && input.readLine().startsWith("id: "), "SSE entrega evento persistido");
                }
                realtime.destroy(); check(realtime.waitFor(5, TimeUnit.SECONDS), "worker detenido sin perder cola");
                leaseChecks(store);
                check(proxy.scheduleAnnual(annualRequest).status.equals("Accepted"), "plan anual reserva dos circuitos atomicamente");
                check(proxy.scheduleAnnual(annualRequest).status.equals("Duplicate"), "plan anual idempotente");
                check(store.annual("fixture-annual").get("status").equals("PENDING"), "sin workers anuales el plan no se declara completo");
                process(Main.class.getName(), "annual", "worker"); process(Main.class.getName(), "annual", "worker");
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(40);
                while (!store.annual("fixture-annual").get("status").equals("COMPLETED") && System.nanoTime() < deadline) Thread.sleep(100);
                check(store.annual("fixture-annual").get("status").equals("COMPLETED"), "workers anuales completan todas las particiones");
                try (var db = store.open(); var statement = Store.sql(db, "SELECT result::text FROM p4_results r JOIN p4_jobs j ON j.id=r.job_id WHERE j.kind='ANNUAL' ORDER BY j.payload->>'circuitId'"); var rows = statement.executeQuery()) {
                    int count = 0;
                    while (rows.next()) {
                        var result = Json.read(rows.getString(1)); count++;
                        check(result.path("months").size() == 12, "cada circuito conserva doce meses");
                        var march = result.path("months").get(2).path("circuit");
                        check(march.path("classification").asText().equals(count == 1 ? "CRITICAL" : "NORMAL"), "racha ordenada y clasificacion R7 real");
                        check(new java.math.BigDecimal(march.path("lossPct").asText()).compareTo(new java.math.BigDecimal(count == 1 ? "20" : "5")) == 0, "balance decimal coincide con oraculo sintetico");
                    }
                    check(count == 2, "consolidacion sin particiones faltantes ni duplicadas");
                }
                var proof = Map.of("status", "PASSED", "checks", checks, "dataset", "SYNTHETIC_MONTHLY_EXCHANGE", "realDatasetExecuted", false,
                        "benchmarkExecuted", false, "analyticsJarSha256", MonthlyFixture.libraryHash(), "historicalManifestSha256", MonthlyFixture.hash(root.resolve("manifest.json")));
                Files.writeString(Path.of("src/arquitectura-distribuida/target/validation-summary.json"), Json.write(proof));
                System.out.println(Json.write(proof));
            }
        } finally {
            for (Process child : CHILDREN) if (child.isAlive()) { child.destroy(); if (!child.waitFor(3, TimeUnit.SECONDS)) child.destroyForcibly(); }
        }
    }
    private static void sourceChecks(Path root, String requestJson) throws Exception {
        var request = Json.read(requestJson); var source = new MonthlyCsvHistoricalSource(root);
        check(source.circuits(request).equals(List.of("C1", "C2")), "inventario historico completo");
        var context = source.context(request, "C1");
        var january = source.month(context, YearMonth.of(2026, 1));
        check(january.size() == 2, "CSV por lotes produce procedencia R7 autentica");
        check(context.balanceCircuit(new CircuitId("C1"), YearMonth.of(2026, 1), january).balance().lossPct().compareTo(new java.math.BigDecimal("20")) == 0, "calculo local usa biblioteca P2");
        var wrong = request.deepCopy(); ((com.fasterxml.jackson.databind.node.ObjectNode) wrong).put("historicalManifestSha256", "0".repeat(64));
        rejects(() -> source.circuits(wrong), "manifiesto alterado rechazado");
        Path csv = root.resolve("C1-2026-01.csv"); byte[] original = Files.readAllBytes(csv);
        try {
            Files.writeString(csv, new String(original, java.nio.charset.StandardCharsets.UTF_8).replace(",800,", ",801,"));
            rejects(() -> source.month(context, YearMonth.of(2026, 1)), "particion alterada rechazada por digest");
        } finally { Files.write(csv, original); }
        var missing = context.balanceCircuit(new CircuitId("C1"), YearMonth.of(2026, 2), List.of()).balance();
        check(!missing.qualityStatus().equals(BalanceQualityStatus.VALID), "faltantes no se convierten en ceros validos");
    }
    private static void leaseChecks(Store store) throws Exception {
        String envelope = Json.write(Map.of("payload", Map.of("reportKind", "TRANSFORMER_OVERLOADED")));
        store.enqueue("abandoned", "fixture-recovery", "FIELD", envelope);
        Process crash = process(LocalIntegrationCheck.class.getName(), "realtime", "crash-after-claim");
        check(crash.waitFor(5, TimeUnit.SECONDS) && crash.exitValue() == 91, "proceso cae tras reclamar trabajo");
        check(store.message("abandoned").get("status").equals("RUNNING"), "trabajo abandonado conserva lease");
        UUID abandonedToken;
        try (var db = store.open(); var statement = Store.sql(db, "SELECT lease_token FROM p4_jobs WHERE id='abandoned'"); var rows = statement.executeQuery()) {
            rows.next(); abandonedToken = rows.getObject(1, UUID.class);
        }
        Thread.sleep(Config.load().leaseSeconds() * 1000L + 300);
        Store.Job recovered = store.claim("realtime");
        check(recovered != null && recovered.id().equals("abandoned") && recovered.attempts() == 2, "otro consumidor recupera lease vencido");
        var stale = new Store.Job(recovered.id(), recovered.run(), recovered.kind(), recovered.payload(), abandonedToken, 1);
        check(!store.complete(stale, "{}", true), "fencing impide commit con token antiguo");
        check(store.complete(recovered, "{}", true), "nuevo propietario confirma una sola vez");
        store.enqueue("retry", "fixture-recovery", "FIELD", envelope); var retry = store.claim("realtime");
        store.fail(retry, false, "SYNTHETIC_TRANSIENT");
        check(store.claim("realtime") == null, "retry respeta demora y evita bucle inmediato");
        Thread.sleep(2200); retry = store.claim("realtime");
        check(retry != null && retry.attempts() == 2, "retry diferido conserva identidad");
        store.fail(retry, true, "SYNTHETIC_PERMANENT");
        check(store.message("retry").get("status").equals("DEAD"), "fallo permanente queda visible");
        Config c = Config.load();
        var limited = new Store(new Config(c.jdbc(), c.user(), c.password(), c.leaseSeconds(), c.maxAttempts(), 1, c.dashboardPort()));
        check(limited.enqueue("capacity-1", "fixture-capacity", "FIELD", envelope).equals("Accepted"), "cola admite hasta capacidad configurada");
        try { limited.enqueue("capacity-2", "fixture-capacity", "FIELD", envelope); throw new AssertionError("No hubo contrapresion"); }
        catch (Store.QueueFull expected) { check(true, "cola llena rechaza nueva admision sin perder confirmados"); }
        check(limited.enqueue("capacity-1", "fixture-capacity", "FIELD", envelope).equals("Duplicate"), "duplicado sigue reconocido con cola llena");
        store.complete(store.claim("realtime"), "{}", false);
    }
}
