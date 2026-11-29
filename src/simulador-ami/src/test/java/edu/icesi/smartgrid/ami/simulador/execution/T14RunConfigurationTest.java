package edu.icesi.smartgrid.ami.simulador.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import edu.icesi.smartgrid.ami.simulador.execution.SimulationRunConfiguration.Profile;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class T14RunConfigurationTest {
    @Test
    void parsesExternalBurstConfigurationAndSeparatesSimulatedFromWallDuration() {
        Properties properties = properties(Profile.BURST);
        properties.setProperty("execution.minimum_wall_interval_ms", "0");
        properties.setProperty("cadence.deviation_reason", "short synthetic fixture interval");
        SimulationRunConfiguration configuration = SimulationRunConfiguration.fromProperties(properties);

        assertEquals("run-fixture", configuration.runId());
        assertEquals(12_345L, configuration.seed());
        assertEquals(2, configuration.deviceCounts().smartMeters());
        assertEquals(4L, configuration.simulatedDuration().toSeconds());
        assertEquals(0L, configuration.executionOptions().minimumWallInterval().toMillis());
        assertEquals("synthetic-empty-scenario-v1", configuration.scenarioId());
    }

    @Test
    void rejectsBurstWithPacingUnknownPropertiesAndInvalidDeviceCounts() {
        Properties pacedBurst = properties(Profile.BURST);
        assertThrows(IllegalArgumentException.class, () -> SimulationRunConfiguration.fromProperties(pacedBurst));

        Properties unknown = properties(Profile.REPLAY);
        unknown.setProperty("hidden.default", "invented");
        assertThrows(IllegalArgumentException.class, () -> SimulationRunConfiguration.fromProperties(unknown));

        Properties missingScenario = properties(Profile.REPLAY);
        missingScenario.remove("scenario.id");
        assertThrows(IllegalArgumentException.class,
                () -> SimulationRunConfiguration.fromProperties(missingScenario));

        Properties negativeCount = properties(Profile.REPLAY);
        negativeCount.setProperty("devices.smart_meters", "-1");
        assertThrows(IllegalArgumentException.class, () -> SimulationRunConfiguration.fromProperties(negativeCount));

        Properties undeclaredCadence = properties(Profile.REPLAY);
        undeclaredCadence.remove("cadence.deviation_reason");
        assertThrows(IllegalArgumentException.class,
                () -> SimulationRunConfiguration.fromProperties(undeclaredCadence));
    }

    @Test
    void rejectsAConfiguredRunWhoseLocalTimestampFormatCannotDisambiguateTheDstFold() {
        Properties ambiguous = properties(Profile.REPLAY);
        ambiguous.setProperty("simulated.start", "2026-11-01T05:59:30Z");
        ambiguous.setProperty("zone", "America/New_York");
        ambiguous.setProperty("cadence.seconds", "30");
        ambiguous.remove("cadence.deviation_reason");

        assertThrows(IllegalArgumentException.class, () -> SimulationRunConfiguration.fromProperties(ambiguous));
    }

    @Test
    void failureProfileRequiresExplicitStableSelectorsAndCannotSynthesizeAcknowledgement() {
        Properties missingSelector = properties(Profile.FAILURE_INJECTION);
        assertThrows(IllegalArgumentException.class,
                () -> SimulationRunConfiguration.fromProperties(missingSelector));

        Properties selected = properties(Profile.FAILURE_INJECTION);
        selected.setProperty("failure.count", "1");
        selected.setProperty("failure.0.source_kind", "SMART_METER");
        selected.setProperty("failure.0.device_id", "SM-1");
        selected.setProperty("failure.0.sequence", "2");
        selected.setProperty("failure.0.outcome", "TIMED_OUT");
        assertEquals(1, SimulationRunConfiguration.fromProperties(selected).injectedFailures().size());

        selected.setProperty("failure.0.outcome", "ACKNOWLEDGED");
        assertThrows(IllegalArgumentException.class,
                () -> SimulationRunConfiguration.fromProperties(selected));
    }

    private static Properties properties(Profile profile) {
        Properties properties = new Properties();
        properties.setProperty("run.id", "run-fixture");
        properties.setProperty("profile", profile.name());
        properties.setProperty("seed", "12345");
        properties.setProperty("simulated.start", "2026-01-01T00:00:00Z");
        properties.setProperty("zone", "UTC");
        properties.setProperty("cadence.seconds", "2");
        properties.setProperty("cadence.deviation_reason", "short synthetic fixture interval");
        properties.setProperty("sample.count", "3");
        properties.setProperty("consumer.profile", "RESIDENTIAL");
        properties.setProperty("devices.smart_meters", "2");
        properties.setProperty("devices.macro_meters", "1");
        properties.setProperty("devices.field_terminals", "1");
        properties.setProperty("execution.max_concurrent", "2");
        properties.setProperty("execution.max_pending", "1");
        properties.setProperty("execution.minimum_wall_interval_ms", "10");
        properties.setProperty("execution.termination_timeout_ms", "1000");
        properties.setProperty("transport.adapter_id", "test-loopback");
        properties.setProperty("attempt.buffer_capacity", "2");
        properties.setProperty("scenario.id", "synthetic-empty-scenario-v1");
        return properties;
    }
}
