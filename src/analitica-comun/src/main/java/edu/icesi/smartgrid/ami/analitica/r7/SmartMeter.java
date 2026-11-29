package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;
import java.util.Optional;

/** El perfil es opcional: la figura 1 ilustra categorías, no el inventario del dataset. */
public record SmartMeter(MeterId id, Optional<ConsumerProfile> profile) {
    public SmartMeter {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(profile, "profile Optional is required");
    }

    public SmartMeter(MeterId id, ConsumerProfile profile) {
        this(id, Optional.of(Objects.requireNonNull(profile, "profile is required")));
    }

    public static SmartMeter withUnknownProfile(MeterId id) {
        return new SmartMeter(id, Optional.empty());
    }
}
