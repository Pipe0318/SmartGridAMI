package edu.icesi.smartgrid.ami.distributed;

import ami.p4v1.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.Map;

/** Small smoke client for the ephemeral Compose deployment created by validate-deployment.ps1. */
public final class DeployedCheck {
    public static void main(String[] args) throws Exception {
        if (!Config.env("AMI_VALIDATION_MODE", "").equals("isolated-postgres") || args.length != 3)
            throw new IllegalStateException("Usar validate-deployment.ps1");
        String api = "http://127.0.0.1:" + Integer.parseInt(args[1]);
        try (var communicator = com.zeroc.Ice.Util.initialize()) {
            var proxy = IngestionPrx.checkedCast(communicator.stringToProxy("P4Ingestion:tcp -h 127.0.0.1 -p " + Integer.parseInt(args[0]))).ice_invocationTimeout(5000);
            var message = new Telemetry("SM-001", "T-001", "2026-01-02 12:00:00", 120, 1, 10, "LAST_GASP");
            var receipt = proxy.receiveTelemetry(message, new Metadata("compose-check-1", "compose-check", "SMART_METER", 1));
            if (!receipt.status.equals("Accepted")) throw new AssertionError("Ingesta Docker: " + receipt.status);
            await(api + "/api/v1/messages/compose-check-1");
            String request = Files.readString(Path.of(args[2]));
            if (!proxy.scheduleAnnual(request).status.equals("Accepted")) throw new AssertionError("Plan anual Docker no aceptado");
            await(api + "/api/v1/runs/fixture-annual");
            var proof = Map.of("status", "PASSED", "deployment", "EPHEMERAL_COMPOSE", "telemetryProcessed", true,
                    "annualSyntheticPartitions", 2, "annualSyntheticMonthsPerCircuit", 12, "benchmarkExecuted", false, "realDatasetExecuted", false);
            Files.writeString(Path.of("src/arquitectura-distribuida/target/deployment-summary.json"), Json.write(proof));
            System.out.println(Json.write(proof));
        }
    }
    private static void await(String url) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        long deadline = System.nanoTime() + Duration.ofSeconds(40).toNanos();
        while (System.nanoTime() < deadline) {
            var response = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200 && Json.read(response.body()).path("status").asText().equals("COMPLETED")) return;
            Thread.sleep(200);
        }
        throw new AssertionError("El despliegue no completo: " + url);
    }
}
