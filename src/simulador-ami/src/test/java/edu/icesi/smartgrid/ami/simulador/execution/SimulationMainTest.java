package edu.icesi.smartgrid.ami.simulador.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;
import org.junit.jupiter.api.Test;

class SimulationMainTest {
    @Test
    void executesExplicitLocalTopologyAndKeepsFieldReportsAsSeparateStreams() throws Exception {
        var manifest = SimulationMain.execute(configuration());

        assertEquals(RunManifest.Status.COMPLETED, manifest.status());
        assertEquals(3, manifest.execution().dispatchedDeviceStreams());
        assertEquals(7, manifest.generatedMessages());
        assertEquals(7, manifest.transport().totalAttempts());
        assertEquals(7, manifest.transport().acknowledged());
        assertEquals(0, manifest.execution().failedEmissions());
        assertEquals("local-demo-01", manifest.configuration().runId());
    }

    @Test
    void rejectsUnknownPropertiesAndInvalidTopologyReferences() {
        Properties unknown = configuration();
        unknown.setProperty("simulaton.typo", "true");
        assertThrows(IllegalArgumentException.class, () -> SimulationMain.execute(unknown));

        Properties orphan = configuration();
        orphan.setProperty("topology.transformer.0.circuit_id", "MISSING-CIRCUIT");
        assertThrows(IllegalArgumentException.class, () -> SimulationMain.execute(orphan));
    }

    @Test
    void runConfigurationIsReproducibleForTheSameSeedAndInputs() throws Exception {
        var first = SimulationMain.execute(configuration());
        var second = SimulationMain.execute(configuration());
        assertEquals(first.generatedMessages(), second.generatedMessages());
        assertEquals(first.transport().acknowledged(), second.transport().acknowledged());
        assertEquals(first.transport().rejected(), second.transport().rejected());
        assertTrue(first.execution().completedDeviceStreams() == second.execution().completedDeviceStreams());
    }

    private static Properties configuration() {
        Properties p = new Properties();
        p.setProperty("run.id", "local-demo-01");
        p.setProperty("profile", "BURST");
        p.setProperty("seed", "42");
        p.setProperty("simulated.start", "2026-01-01T00:00:00Z");
        p.setProperty("zone", "UTC");
        p.setProperty("cadence.seconds", "60");
        p.setProperty("sample.count", "3");
        p.setProperty("consumer.profile", "RESIDENTIAL");
        p.setProperty("devices.smart_meters", "1");
        p.setProperty("devices.macro_meters", "1");
        p.setProperty("devices.field_terminals", "1");
        p.setProperty("execution.max_concurrent", "2");
        p.setProperty("execution.max_pending", "1");
        p.setProperty("execution.minimum_wall_interval_ms", "0");
        p.setProperty("execution.termination_timeout_ms", "2000");
        p.setProperty("transport.adapter_id", "local");
        p.setProperty("attempt.buffer_capacity", "16");
        p.setProperty("scenario.id", "test-events");
        p.setProperty("measurement.voltage_rms", "230");
        p.setProperty("measurement.smart_active_power_kw", "1.2");
        p.setProperty("measurement.macro_active_power_kw", "4.2");
        p.setProperty("topology.circuit.count", "1");
        p.setProperty("topology.circuit.0.id", "C-1");
        p.setProperty("topology.transformer.count", "1");
        p.setProperty("topology.transformer.0.id", "T-1");
        p.setProperty("topology.transformer.0.circuit_id", "C-1");
        p.setProperty("topology.smart_meter.count", "1");
        p.setProperty("topology.smart_meter.0.id", "SM-1");
        p.setProperty("topology.smart_meter.0.transformer_id", "T-1");
        p.setProperty("topology.macro_meter.count", "1");
        p.setProperty("topology.macro_meter.0.id", "MM-1");
        p.setProperty("topology.macro_meter.0.transformer_id", "T-1");
        p.setProperty("topology.field_terminal.count", "1");
        p.setProperty("topology.field_terminal.0.id", "FT-1");
        p.setProperty("scenario.event.count", "1");
        p.setProperty("scenario.event.0.source_kind", "SMART_METER");
        p.setProperty("scenario.event.0.device_id", "SM-1");
        p.setProperty("scenario.event.0.ordinal", "1");
        p.setProperty("scenario.event.0.kind", "OVERLOAD");
        p.setProperty("scenario.event.0.code", "Overload");
        p.setProperty("scenario.event.0.threshold", "2.0");
        p.setProperty("scenario.event.0.value", "3.5");
        p.setProperty("field_report.count", "1");
        p.setProperty("field_report.0.terminal_id", "FT-1");
        p.setProperty("field_report.0.report_kind", "PRIMARY_FUSE_BLOWN");
        p.setProperty("field_report.0.affected_asset_id", "FUSE-1");
        p.setProperty("field_report.0.reported_at", "2026-01-01T00:05:00Z");
        return p;
    }
}
