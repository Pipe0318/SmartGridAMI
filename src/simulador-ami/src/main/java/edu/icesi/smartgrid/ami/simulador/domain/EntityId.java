package edu.icesi.smartgrid.ami.simulador.domain;

import java.util.Objects;

/** Stable, case-sensitive identifier used by the simulator's local domain model. */
public record EntityId(String value) implements Comparable<EntityId> {
    /** Candidate limit from P2-CONTRACT-01 v0.1; confirm with consumers before wire use. */
    public static final int PROVISIONAL_MAX_CODE_POINTS = 128;

    public EntityId {
        Objects.requireNonNull(value, "value");
        rejectIsolatedSurrogates(value);
        int codePointCount = value.codePointCount(0, value.length());
        if (value.isBlank() || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Identifier must be non-blank and contain no control characters");
        }
        if (codePointCount > PROVISIONAL_MAX_CODE_POINTS) {
            throw new IllegalArgumentException("Identifier exceeds the provisional 128 code point limit");
        }
    }

    private static void rejectIsolatedSurrogates(String value) {
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (Character.isHighSurrogate(current)) {
                if (index + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(index + 1))) {
                    throw new IllegalArgumentException("Identifier must contain valid Unicode scalar values");
                }
                index++;
            } else if (Character.isLowSurrogate(current)) {
                throw new IllegalArgumentException("Identifier must contain valid Unicode scalar values");
            }
        }
    }

    @Override
    public int compareTo(EntityId other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value;
    }
}
