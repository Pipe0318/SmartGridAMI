package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

/** One classified monthly output and the immutable cursor for the following month. */
public record R7ClassifiedPartition<T>(T balance, R7ClassificationCursor nextCursor) {
    public R7ClassifiedPartition {
        Objects.requireNonNull(balance, "balance is required");
        Objects.requireNonNull(nextCursor, "nextCursor is required");
    }
}
