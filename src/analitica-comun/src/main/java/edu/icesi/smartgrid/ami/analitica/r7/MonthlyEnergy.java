package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Energía mensual ya normalizada. Null representa ausencia/desconocimiento; cero es un valor medido. */
public record MonthlyEnergy(MeterId deviceId, MeterKind meterKind,
                            NormalizationPolicyVersion normalizationPolicyVersion,
                            AssociationId topologyAssociationId, TransformerId transformerId,
                            YearMonth month, BigDecimal energyKwh, BigDecimal coverageFraction,
                            EnergyQualityStatus qualityStatus, Set<QualityFlag> qualityFlags) {
    public MonthlyEnergy {
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(meterKind, "meterKind is required");
        Objects.requireNonNull(normalizationPolicyVersion, "normalizationPolicyVersion is required");
        Objects.requireNonNull(topologyAssociationId, "topologyAssociationId is required");
        Objects.requireNonNull(transformerId, "transformerId is required");
        Objects.requireNonNull(month, "month is required");
        qualityFlags = DomainValidation.immutableFlags(qualityFlags);
        DomainValidation.validateEnergyState(energyKwh, coverageFraction, qualityStatus, qualityFlags);
    }

    public Optional<BigDecimal> knownEnergyKwh() { return Optional.ofNullable(energyKwh); }
    public Optional<BigDecimal> knownCoverageFraction() { return Optional.ofNullable(coverageFraction); }
}
