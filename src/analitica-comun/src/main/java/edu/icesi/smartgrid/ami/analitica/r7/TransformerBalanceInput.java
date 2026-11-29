package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Datos normalizados y población esperada para un transformador/mes; no ejecuta el balance. */
public record TransformerBalanceInput(TransformerId transformerId, CircuitId circuitId, YearMonth month,
                                      List<MeterId> expectedSmartMeterIds,
                                      Optional<MonthlyEnergy> macroEnergy, List<MonthlyEnergy> smartEnergies) {
    public TransformerBalanceInput {
        Objects.requireNonNull(transformerId, "transformerId is required");
        Objects.requireNonNull(circuitId, "circuitId is required");
        Objects.requireNonNull(month, "month is required");
        Objects.requireNonNull(macroEnergy, "macroEnergy Optional is required");
        expectedSmartMeterIds = List.copyOf(Objects.requireNonNull(expectedSmartMeterIds, "expectedSmartMeterIds is required"));
        smartEnergies = List.copyOf(Objects.requireNonNull(smartEnergies, "smartEnergies is required"));
        HashSet<MeterId> expectedIds = new HashSet<>(expectedSmartMeterIds);
        if (expectedIds.size() != expectedSmartMeterIds.size()) {
            throw new IllegalArgumentException("expected smart meter IDs must be unique");
        }
        expectedSmartMeterIds.forEach(id -> Objects.requireNonNull(id, "expected smart meter ID is required"));
        macroEnergy.ifPresent(energy -> requireEnergy(energy, MeterKind.TRANSFORMER_MACRO_METER, transformerId, month));
        HashSet<MeterId> observedIds = new HashSet<>();
        for (MonthlyEnergy energy : smartEnergies) {
            Objects.requireNonNull(energy, "smart energy is required");
            requireEnergy(energy, MeterKind.SMART_METER, transformerId, month);
            if (!expectedIds.contains(energy.deviceId())) {
                throw new IllegalArgumentException("observed smart meter is not in the expected population: " + energy.deviceId().value());
            }
            if (!observedIds.add(energy.deviceId())) {
                throw new IllegalArgumentException("duplicate monthly energy for smart meter: " + energy.deviceId().value());
            }
        }
    }

    private static void requireEnergy(MonthlyEnergy energy, MeterKind expectedKind,
                                      TransformerId expectedTransformer, YearMonth expectedMonth) {
        if (energy.meterKind() != expectedKind || !energy.transformerId().equals(expectedTransformer)
                || !energy.month().equals(expectedMonth)) {
            throw new IllegalArgumentException("monthly energy does not match the expected meter kind, transformer and month");
        }
    }

    public int expectedSmartMeterCount() { return expectedSmartMeterIds.size(); }
    public int observedSmartMeterCount() { return smartEnergies.size(); }
}
