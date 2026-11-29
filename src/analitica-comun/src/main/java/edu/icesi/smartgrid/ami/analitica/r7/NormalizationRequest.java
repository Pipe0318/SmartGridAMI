package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/** One device-month partition plus only the boundary observations needed to resolve it. */
public record NormalizationRequest(DataVersion dataVersion, MeterId deviceId, MeterKind meterKind,
                                   YearMonth month, ZoneId reportingZone,
                                   TopologySnapshot topology, R7Policy r7Policy,
                                   EnergyNormalizationPolicy sourcePolicy,
                                   List<EnergyObservation> observations,
                                   TopologyIndex topologyIndex) {
    /** Source-compatible constructor; large-volume callers should share an index across partitions. */
    public NormalizationRequest(DataVersion dataVersion, MeterId deviceId, MeterKind meterKind,
                                YearMonth month, ZoneId reportingZone,
                                TopologySnapshot topology, R7Policy r7Policy,
                                EnergyNormalizationPolicy sourcePolicy,
                                List<EnergyObservation> observations) {
        this(dataVersion, deviceId, meterKind, month, reportingZone, topology, r7Policy,
                sourcePolicy, observations, TopologyIndex.forSnapshot(topology));
    }

    public NormalizationRequest {
        Objects.requireNonNull(dataVersion, "dataVersion is required");
        Objects.requireNonNull(deviceId, "deviceId is required");
        Objects.requireNonNull(meterKind, "meterKind is required");
        Objects.requireNonNull(month, "month is required");
        Objects.requireNonNull(reportingZone, "reportingZone is required");
        Objects.requireNonNull(topology, "topology is required");
        Objects.requireNonNull(topologyIndex, "topologyIndex is required");
        if (!topologyIndex.isFor(topology)) {
            throw new IllegalArgumentException("topology index must be built for the exact normalization snapshot");
        }
        Objects.requireNonNull(r7Policy, "r7Policy is required");
        Objects.requireNonNull(sourcePolicy, "sourcePolicy is required");
        observations = List.copyOf(Objects.requireNonNull(observations, "observations is required"));
        for (EnergyObservation observation : observations) {
            Objects.requireNonNull(observation, "observation is required");
            if (!observation.deviceId().equals(deviceId)) {
                throw new IllegalArgumentException("normalization partition may contain only its declared device");
            }
        }
    }
}
