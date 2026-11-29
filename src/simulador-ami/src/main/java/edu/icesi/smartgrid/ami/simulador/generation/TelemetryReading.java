package edu.icesi.smartgrid.ami.simulador.generation;

import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Objects;

/**
 * Local Java projection of the seven logical R12 fields. This record is not a wire contract.
 */
public record TelemetryReading(
        EntityId meterId,
        EntityId transformerId,
        String timestamp,
        BigDecimal voltageRms,
        BigDecimal activePower,
        BigDecimal cumulativeKwh,
        String eventCode) {
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT);

    public TelemetryReading {
        Objects.requireNonNull(meterId, "meterId");
        Objects.requireNonNull(transformerId, "transformerId");
        Objects.requireNonNull(timestamp, "timestamp");
        Objects.requireNonNull(voltageRms, "voltageRms");
        Objects.requireNonNull(activePower, "activePower");
        Objects.requireNonNull(cumulativeKwh, "cumulativeKwh");
        Objects.requireNonNull(eventCode, "eventCode");
        if (eventCode.isBlank()) {
            throw new IllegalArgumentException("eventCode must be non-blank");
        }
        try {
            LocalDateTime.parse(timestamp, TIMESTAMP_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("timestamp must use strict uuuu-MM-dd HH:mm:ss format", ex);
        }
    }
}
