package edu.icesi.smartgrid.ami.analitica.r7;

import java.time.YearMonth;
import java.util.Objects;

/** Immutable opaque continuation state for classifying one entity's monthly series. */
public final class R7ClassificationCursor {
    private final R7ProcessingContext context;
    private final TransformerId transformerId;
    private final CircuitId circuitId;
    private final YearMonth nextMonth;
    private final int consecutiveAboveThreshold;
    private final boolean complete;

    R7ClassificationCursor(R7ProcessingContext context, TransformerId transformerId, CircuitId circuitId,
                           YearMonth nextMonth, int consecutiveAboveThreshold, boolean complete) {
        this.context = Objects.requireNonNull(context, "context is required");
        this.transformerId = transformerId;
        this.circuitId = circuitId;
        this.nextMonth = Objects.requireNonNull(nextMonth, "nextMonth is required");
        if ((transformerId == null) == (circuitId == null)) {
            throw new IllegalArgumentException("cursor must identify exactly one entity kind");
        }
        if (consecutiveAboveThreshold < 0 || nextMonth.isBefore(context.firstMonth())
                || nextMonth.isAfter(context.lastMonth()) && !complete) {
            throw new IllegalArgumentException("cursor position or consecutive-month count is invalid");
        }
        this.consecutiveAboveThreshold = consecutiveAboveThreshold;
        this.complete = complete;
    }

    public R7ProcessingContext context() { return context; }
    public TransformerId transformerId() { return transformerId; }
    public CircuitId circuitId() { return circuitId; }
    public YearMonth nextMonth() { return nextMonth; }
    public int consecutiveAboveThreshold() { return consecutiveAboveThreshold; }
    public boolean isComplete() { return complete; }

    R7ClassificationCursor advance(int nextStreak) {
        if (nextMonth.equals(context.lastMonth())) {
            return new R7ClassificationCursor(context, transformerId, circuitId,
                    nextMonth, nextStreak, true);
        }
        return new R7ClassificationCursor(context, transformerId, circuitId,
                nextMonth.plusMonths(1), nextStreak, false);
    }
}
