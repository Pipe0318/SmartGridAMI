package edu.icesi.smartgrid.ami.simulador.transport;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Objects;

/** Caller-supplied Ice proxy references, timeout and explicit report timestamp zone. */
public record IceClientConfiguration(
        String telemetryProxy,
        String fieldReportProxy,
        Duration invocationTimeout,
        ZoneId fieldReportZone) {
    public IceClientConfiguration {
        Objects.requireNonNull(telemetryProxy, "telemetryProxy");
        Objects.requireNonNull(fieldReportProxy, "fieldReportProxy");
        Objects.requireNonNull(invocationTimeout, "invocationTimeout");
        Objects.requireNonNull(fieldReportZone, "fieldReportZone");
        if (telemetryProxy.isBlank() || fieldReportProxy.isBlank()) {
            throw new IllegalArgumentException("Ice proxy references must not be blank");
        }
        if (invocationTimeout.isNegative() || invocationTimeout.isZero()) {
            throw new IllegalArgumentException("invocationTimeout must be positive");
        }
        long timeoutMillis;
        try {
            timeoutMillis = invocationTimeout.toMillis();
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("invocationTimeout must fit Ice's millisecond timeout", overflow);
        }
        if (timeoutMillis < 1 || timeoutMillis > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("invocationTimeout must be between 1 and Integer.MAX_VALUE milliseconds");
        }
        if (!invocationTimeout.equals(Duration.ofMillis(timeoutMillis))) {
            throw new IllegalArgumentException("invocationTimeout must use whole milliseconds");
        }
    }

    public int invocationTimeoutMillis() {
        return Math.toIntExact(invocationTimeout.toMillis());
    }
}
