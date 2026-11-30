package edu.icesi.smartgrid.ami.distributed;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;

/** PostgreSQL durable broker. Every call owns its connection; no connection is shared by workers. */
public final class Store implements WorkQueue {
    private final Config config;
    public Store(Config config) { this.config = config; }
    Connection open() throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("user", config.user()); properties.setProperty("password", config.password());
        properties.setProperty("connectTimeout", "5"); properties.setProperty("socketTimeout", "30");
        return DriverManager.getConnection(config.jdbc(), properties);
    }
    public void migrate() throws Exception {
        try (var in = Store.class.getResourceAsStream("/schema.sql")) {
            if (in == null) throw new IllegalStateException("Falta schema.sql");
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            try (var db = open(); var statement = db.createStatement()) { statement.execute(sql); }
        }
    }
    @FunctionalInterface interface Transaction<T> { T run(Connection db) throws Exception; }
    <T> T transaction(Transaction<T> work) throws Exception {
        try (var db = open()) {
            db.setAutoCommit(false);
            try { T result = work.run(db); db.commit(); return result; }
            catch (Exception e) { db.rollback(); throw e; }
        }
    }
    static PreparedStatement sql(Connection db, String query, Object... args) throws SQLException {
        var statement = db.prepareStatement(query);
        try { for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]); return statement; }
        catch (SQLException e) { statement.close(); throw e; }
    }
    static int update(Connection db, String query, Object... args) throws SQLException {
        try (var statement = sql(db, query, args)) { return statement.executeUpdate(); }
    }
    static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public boolean knownDevice(String id, String transformer, String source) throws SQLException {
        try (var db = open(); var statement = sql(db,
                "SELECT 1 FROM p4_devices WHERE id=? AND source_kind=? AND transformer_id IS NOT DISTINCT FROM ?",
                id, source, transformer); var rows = statement.executeQuery()) { return rows.next(); }
    }
    private static String previous(Connection db, String id, String fingerprint) throws SQLException {
        try (var statement = sql(db, "SELECT fingerprint FROM p4_jobs WHERE id=?", id); var rows = statement.executeQuery()) {
            return rows.next() ? (rows.getString(1).equals(fingerprint) ? "Duplicate" : "Conflict") : null;
        }
    }
    private void capacity(Connection db, int required) throws Exception {
        // Serializes admissions so concurrent ingress nodes cannot exceed the configured capacity.
        try (var statement = sql(db, "SELECT pg_advisory_xact_lock(41001)")) { statement.execute(); }
        try (var statement = sql(db, "SELECT count(*) FROM p4_jobs WHERE status IN ('QUEUED','RUNNING')"); var rows = statement.executeQuery()) {
            rows.next(); if (rows.getLong(1) + required > config.capacity()) throw new QueueFull();
        }
    }
    public String enqueue(String id, String run, String kind, String payload) throws Exception {
        return transaction(db -> {
            capacity(db, 0);
            String prior = previous(db, id, hash(payload));
            if (prior != null) return prior;
            capacity(db, 1);
            update(db, "INSERT INTO p4_jobs(id,run_id,kind,fingerprint,payload) VALUES (?,?,?,?,?::jsonb)", id, run, kind, hash(payload), payload);
            return "Accepted";
        });
    }
    public String enqueueAnnual(String run, String request, List<String> circuits) throws Exception {
        var ordered = circuits.stream().sorted().toList();
        if (ordered.isEmpty() || new HashSet<>(ordered).size() != ordered.size()) throw new IllegalArgumentException("Particiones invalidas");
        String manifest = Json.write(Map.of("request", Json.read(request), "circuits", ordered));
        return transaction(db -> {
            capacity(db, 0);
            try (var statement = sql(db, "SELECT fingerprint FROM p4_annual_runs WHERE run_id=?", run); var rows = statement.executeQuery()) {
                if (rows.next()) return rows.getString(1).equals(hash(manifest)) ? "Duplicate" : "Conflict";
            }
            capacity(db, ordered.size());
            update(db, "INSERT INTO p4_annual_runs VALUES (?,?,?::jsonb,?)", run, hash(manifest), manifest, ordered.size());
            for (String circuit : ordered) {
                String id = "annual:" + hash(Json.write(List.of(run, circuit)));
                String payload = Json.write(Map.of("request", Json.read(request), "circuitId", circuit));
                update(db, "INSERT INTO p4_jobs(id,run_id,kind,fingerprint,payload) VALUES (?,?,'ANNUAL',?,?::jsonb)", id, run, hash(payload), payload);
            }
            return "Accepted";
        });
    }
    public record Job(String id, String run, String kind, String payload, UUID token, int attempts) { }
    public Job claim(String queue) throws Exception {
        return transaction(db -> {
            String filter = queue.equals("annual") ? "kind='ANNUAL'" : "kind IN ('TELEMETRY','FIELD')";
            // Exhausted leases become visible failures even if a worker died on its last attempt.
            update(db, "UPDATE p4_jobs SET status='DEAD',error_code='LEASE_EXHAUSTED',lease_token=NULL WHERE " + filter
                    + " AND status='RUNNING' AND lease_until<clock_timestamp() AND attempts>=?", config.maxAttempts());
            try (var statement = sql(db, "SELECT id,run_id,kind,payload::text,attempts FROM p4_jobs WHERE " + filter
                    + " AND attempts<? AND ((status='QUEUED' AND available_at<=clock_timestamp()) OR (status='RUNNING' AND lease_until<clock_timestamp()))"
                    + " ORDER BY available_at,accepted_at,id LIMIT 1 FOR UPDATE SKIP LOCKED", config.maxAttempts()); var rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                UUID token = UUID.randomUUID();
                String id = rows.getString(1);
                update(db, "UPDATE p4_jobs SET status='RUNNING',attempts=attempts+1,lease_token=?,lease_until=clock_timestamp()+(? * interval '1 second') WHERE id=?",
                        token, config.leaseSeconds(), id);
                return new Job(id, rows.getString(2), rows.getString(3), rows.getString(4), token, rows.getInt(5) + 1);
            }
        });
    }
    public boolean renew(Job job) throws SQLException {
        try (var db = open()) {
            return update(db, "UPDATE p4_jobs SET lease_until=clock_timestamp()+(? * interval '1 second') WHERE id=? AND status='RUNNING' AND lease_token=? AND lease_until>clock_timestamp()",
                    config.leaseSeconds(), job.id(), job.token()) == 1;
        }
    }
    public boolean complete(Job job, String result, boolean notify) throws Exception {
        return transaction(db -> {
            // Fencing: an expired or reassigned worker cannot publish results or notifications.
            int changed = update(db, "UPDATE p4_jobs SET status='COMPLETED',completed_at=clock_timestamp(),lease_token=NULL,error_code=NULL WHERE id=? AND status='RUNNING' AND lease_token=? AND lease_until>clock_timestamp()",
                    job.id(), job.token());
            if (changed == 0) return false;
            update(db, "INSERT INTO p4_results VALUES (?,?::jsonb)", job.id(), result);
            if (job.kind().equals("TELEMETRY")) {
                var p = Json.read(job.payload()).get("payload");
                update(db, "INSERT INTO p4_telemetry VALUES (?::timestamp,?,?,?,?,?,?,?)", p.get("timestamp").asText(), job.id(), p.get("meterId").asText(), p.get("transformerId").asText(), p.get("voltageRms").asDouble(), p.get("activePower").asDouble(), p.get("cumulativeKwh").decimalValue(), p.get("eventCode").asText());
                update(db, "INSERT INTO p4_network_state VALUES (?,?,?,?) ON CONFLICT(meter_id) DO UPDATE SET measured_at=EXCLUDED.measured_at,event_code=EXCLUDED.event_code,message_id=EXCLUDED.message_id WHERE EXCLUDED.measured_at>p4_network_state.measured_at OR (EXCLUDED.measured_at=p4_network_state.measured_at AND EXCLUDED.message_id>p4_network_state.message_id)",
                        p.get("meterId").asText(), p.get("timestamp").asText(), p.get("eventCode").asText(), job.id());
            }
            if (notify) {
                String event = job.kind().equals("ANNUAL")
                        ? Json.write(Map.of("messageId", job.id(), "runId", job.run(), "kind", "ANNUAL", "status", "COMPLETED"))
                        : result;
                update(db, "INSERT INTO p4_outbox(event_id,payload) VALUES (?,?::jsonb)", job.id(), event);
            }
            return true;
        });
    }
    @FunctionalInterface public interface Publisher { void publish(String id, String payload) throws Exception; }
    public boolean relayOne(Publisher publisher) throws Exception {
        return transaction(db -> {
            try (var statement = sql(db, "SELECT event_id,payload::text,attempts FROM p4_outbox WHERE NOT published AND available_at<=clock_timestamp() ORDER BY available_at,event_id LIMIT 1 FOR UPDATE SKIP LOCKED"); var rows = statement.executeQuery()) {
                if (!rows.next()) return false;
                String id = rows.getString(1); int attempts = rows.getInt(3) + 1;
                try {
                    publisher.publish(id, rows.getString(2));
                    update(db, "UPDATE p4_outbox SET published=TRUE,attempts=?,published_at=clock_timestamp() WHERE event_id=?", attempts, id);
                } catch (Exception failure) {
                    update(db, "UPDATE p4_outbox SET attempts=?,available_at=clock_timestamp()+(? * interval '1 second') WHERE event_id=?", attempts, Math.min(60, 1 << Math.min(attempts, 6)), id);
                    System.err.println("Publicacion pendiente: " + failure.getClass().getSimpleName());
                }
                return true;
            }
        });
    }
    public boolean consumeEvent(String id, String payload) throws Exception {
        var event = Json.read(payload);
        if (!id.equals(Json.text(event, "messageId"))) throw new IllegalArgumentException("Identidad de evento inconsistente");
        String canonical = Json.write(event), fingerprint = hash(canonical);
        return transaction(db -> {
            // Commit-order lock prevents cursor gaps from hiding a late committed event.
            try (var lock = sql(db, "SELECT pg_advisory_xact_lock(41002)")) { lock.execute(); }
            try (var statement = sql(db, "SELECT fingerprint FROM p4_inbox WHERE event_id=?", id); var prior = statement.executeQuery()) {
                if (prior.next()) {
                    if (!prior.getString(1).equals(fingerprint)) throw new IllegalArgumentException("Evento duplicado con otro contenido");
                    update(db, "UPDATE p4_inbox SET duplicates=duplicates+1 WHERE event_id=?", id);
                    return false;
                }
            }
            update(db, "INSERT INTO p4_inbox(event_id,fingerprint) VALUES (?,?)", id, fingerprint);
            if (event.path("kind").asText().equals("TELEMETRY")) {
                var p = event.get("payload");
                update(db, "INSERT INTO p4_cod_state VALUES (?,?,?,?) ON CONFLICT(meter_id) DO UPDATE SET measured_at=EXCLUDED.measured_at,event_code=EXCLUDED.event_code,message_id=EXCLUDED.message_id WHERE EXCLUDED.measured_at>p4_cod_state.measured_at OR (EXCLUDED.measured_at=p4_cod_state.measured_at AND EXCLUDED.message_id>p4_cod_state.message_id)", Json.text(p,"meterId"), Json.text(p,"timestamp"), Json.text(p,"eventCode"), id);
            }
            update(db, "INSERT INTO p4_notifications(job_id,event_type,payload) VALUES (?,?,?::jsonb)", id, Json.text(event,"kind"), canonical);
            return true;
        });
    }
    public Map<String,Object> snapshot() throws Exception {
        try (var db = open()) {
            db.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ); db.setAutoCommit(false);
            var states = new ArrayList<Map<String,Object>>(); long cursor;
            try (var s=sql(db,"SELECT COALESCE(MAX(cursor),0) FROM p4_notifications");var r=s.executeQuery()) { r.next(); cursor=r.getLong(1); }
            try (var s=sql(db,"SELECT d.id,d.transformer_id,s.measured_at,s.event_code,s.message_id FROM p4_devices d LEFT JOIN p4_cod_state s ON s.meter_id=d.id WHERE d.source_kind<>'FIELD_TERMINAL' ORDER BY d.id");var r=s.executeQuery()) {
                while(r.next()) { var row=new LinkedHashMap<String,Object>(); row.put("meterId",r.getString(1));row.put("transformerId",r.getString(2));row.put("timestamp",r.getString(3));row.put("eventCode",r.getString(4));row.put("messageId",r.getString(5));states.add(row); }
            }
            db.commit(); return Map.of("cursor",Long.toString(cursor),"devices",states);
        }
    }
    public void fail(Job job, boolean permanent, String code) throws SQLException {
        try (var db = open()) {
            boolean dead = permanent || job.attempts() >= config.maxAttempts();
            int delay = Math.min(60, 1 << Math.min(job.attempts(), 6));
            update(db, "UPDATE p4_jobs SET status=?,error_code=?,lease_token=NULL,available_at=clock_timestamp()+(? * interval '1 second') WHERE id=? AND status='RUNNING' AND lease_token=? AND lease_until>clock_timestamp()",
                    dead ? "DEAD" : "QUEUED", code, delay, job.id(), job.token());
        }
    }
    public List<Map<String, Object>> events(long after) throws SQLException {
        var result = new ArrayList<Map<String, Object>>();
        try (var db = open(); var statement = sql(db, "SELECT cursor,job_id,event_type,payload::text,committed_at FROM p4_notifications WHERE cursor>? ORDER BY cursor LIMIT 100", after); var rows = statement.executeQuery()) {
            while (rows.next()) result.add(Map.of("cursor", rows.getLong(1), "messageId", rows.getString(2), "type", rows.getString(3), "payload", Json.read(rows.getString(4)), "committedAt", rows.getString(5)));
        }
        return result;
    }
    public Map<String, Object> message(String id) throws SQLException {
        try (var db = open(); var statement = sql(db, "SELECT j.status,j.attempts,j.error_code,j.accepted_at,j.completed_at,r.result::text,j.run_id,j.kind FROM p4_jobs j LEFT JOIN p4_results r ON r.job_id=j.id WHERE j.id=?", id); var rows = statement.executeQuery()) {
            if (!rows.next()) return Map.of("status", "NOT_FOUND");
            var result = new LinkedHashMap<String, Object>();
            result.put("status", rows.getString(1)); result.put("attempts", rows.getInt(2)); result.put("errorCode", rows.getString(3));
            result.put("acceptedAt", rows.getString(4)); result.put("completedAt", rows.getString(5));
            result.put("result", rows.getString(6) == null ? null : Json.read(rows.getString(6)));
            result.put("messageId", id); result.put("runId", rows.getString(7)); result.put("kind", rows.getString(8));
            return result;
        }
    }
    public Map<String, Object> annual(String run) throws SQLException {
        try (var db = open(); var statement = sql(db,
                "SELECT a.expected_partitions,count(j.id) FILTER(WHERE j.status='COMPLETED'),count(j.id) FILTER(WHERE j.status='DEAD') FROM p4_annual_runs a LEFT JOIN p4_jobs j ON j.run_id=a.run_id AND j.kind='ANNUAL' WHERE a.run_id=? GROUP BY a.expected_partitions", run); var rows = statement.executeQuery()) {
            if (!rows.next()) return Map.of("status", "NOT_FOUND");
            long expected = rows.getLong(1), done = rows.getLong(2), dead = rows.getLong(3);
            var partitions = new ArrayList<Map<String, Object>>();
            try (var jobs = sql(db, "SELECT id,status,payload->>'circuitId' FROM p4_jobs WHERE run_id=? AND kind='ANNUAL' ORDER BY payload->>'circuitId'", run); var items = jobs.executeQuery()) {
                while (items.next()) partitions.add(Map.of("messageId", items.getString(1), "status", items.getString(2), "circuitId", items.getString(3)));
            }
            return Map.of("status", done == expected ? "COMPLETED" : dead > 0 ? "FAILED" : "PENDING", "expected", expected, "completed", done, "dead", dead, "partitions", partitions);
        }
    }
    public static final class QueueFull extends Exception { }
}
