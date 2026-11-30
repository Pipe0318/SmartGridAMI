package edu.icesi.smartgrid.ami.simulador.scenario;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator;
import edu.icesi.smartgrid.ami.simulador.generation.EmissionPlan;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.ConsumerProfile;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.GenerationRequest;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.Measurements;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryGenerator.MeasurementProfile;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import java.math.BigDecimal;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;

/** Applies an immutable critical-event plan to T10's lazy device sequence. */
public final class ScenarioTelemetryGenerator {
    private ScenarioTelemetryGenerator() {}

    public static Iterator<TelemetryReading> generateSmartMeter(
            TopologySnapshot topology,
            EntityId meterId,
            ConsumerProfile consumerProfile,
            GenerationRequest request,
            MeasurementProfile profile,
            CriticalScenarioPlan plan) {
        Objects.requireNonNull(plan, "plan");
        requireMatchingCount(request, plan);
        Iterator<TelemetryReading> generated = TelemetryGenerator.generateSmartMeter(
                topology, meterId, consumerProfile, request, withScenarioPower(profile, plan));
        return applyPlan(generated, plan);
    }

    public static Iterator<TelemetryReading> generateMacroMeter(
            TopologySnapshot topology,
            EntityId meterId,
            GenerationRequest request,
            MeasurementProfile profile,
            CriticalScenarioPlan plan) {
        Objects.requireNonNull(plan, "plan");
        requireMatchingCount(request, plan);
        Iterator<TelemetryReading> generated = TelemetryGenerator.generateMacroMeter(
                topology, meterId, request, withScenarioPower(profile, plan));
        return applyPlan(generated, plan);
    }

    private static MeasurementProfile withScenarioPower(MeasurementProfile profile, CriticalScenarioPlan plan) {
        Objects.requireNonNull(profile, "profile");
        return context -> {
            Measurements original = Objects.requireNonNull(profile.sample(context), "profile result");
            BigDecimal effectivePower = plan.effectivePowerAt(context.ordinal()).orElse(null);
            return effectivePower == null ? original : new Measurements(original.voltageRms(), effectivePower);
        };
    }

    private static Iterator<TelemetryReading> applyPlan(
            Iterator<TelemetryReading> source, CriticalScenarioPlan plan) {
        return new ScenarioIterator(source, plan);
    }

    private static final class ScenarioIterator implements Iterator<TelemetryReading>, EmissionPlan {
        private final Iterator<TelemetryReading> source;
        private final CriticalScenarioPlan plan;
        private int ordinal;
        private TelemetryReading next;
        private boolean prepared;

        private ScenarioIterator(Iterator<TelemetryReading> source, CriticalScenarioPlan plan) {
            this.source = source;
            this.plan = plan;
        }

        @Override
        public boolean hasNext() {
            prepareNext();
            return next != null;
        }

        @Override
        public TelemetryReading next() {
            prepareNext();
            if (next == null) {
                throw new NoSuchElementException();
            }
            TelemetryReading result = next;
            next = null;
            prepared = false;
            return result;
        }

        @Override
        public long plannedSourceMessages() {
            return plan.sampleCount();
        }

        @Override
        public long intentionallySuppressedMessages() {
            return plan.intentionallySuppressedSampleCount();
        }

        private void prepareNext() {
            if (prepared) {
                return;
            }
            prepared = true;
            while (source.hasNext()) {
                int currentOrdinal = ordinal++;
                TelemetryReading generated = source.next();
                if (plan.suppresses(currentOrdinal)) {
                    continue;
                }
                CriticalTelemetryScenario scenario = plan.scenarioAt(currentOrdinal).orElse(null);
                if (scenario != null) {
                    next = applyScenario(generated, scenario);
                    return;
                }
                CriticalTelemetryScenario recovery = plan.recoveryAt(currentOrdinal).orElse(null);
                next = recovery == null ? generated : withEventCode(generated, recovery.recoveryEventCode());
                return;
            }
            next = null;
        }
    }

    private static TelemetryReading applyScenario(
            TelemetryReading reading, CriticalTelemetryScenario scenario) {
        BigDecimal voltage = reading.voltageRms();
        switch (scenario.kind()) {
            case VOLTAGE_DROP, OVERVOLTAGE -> voltage = scenario.eventValue();
            case OVERLOAD, LAST_GASP -> {
                // The scenario power already entered T10 before energy integration.
            }
            case TAMPER -> {
                // Alarm only; the profile's measurements remain unchanged.
            }
        }
        return copy(reading, voltage, reading.activePower(), scenario.eventCode());
    }

    private static TelemetryReading withEventCode(TelemetryReading reading, String eventCode) {
        return copy(reading, reading.voltageRms(), reading.activePower(), eventCode);
    }

    private static TelemetryReading copy(
            TelemetryReading reading, BigDecimal voltage, BigDecimal activePower, String eventCode) {
        return new TelemetryReading(reading.meterId(), reading.transformerId(), reading.timestamp(),
                voltage, activePower, reading.cumulativeKwh(), eventCode);
    }

    private static void requireMatchingCount(GenerationRequest request, CriticalScenarioPlan plan) {
        Objects.requireNonNull(request, "request");
        if (plan.sampleCount() != request.sampleCount()) {
            throw new IllegalArgumentException("scenario plan sampleCount must match the generation request");
        }
    }
}
