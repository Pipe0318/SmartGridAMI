package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

/** Stateless one-month classifier; all streak state is returned in an immutable cursor. */
public final class R7StreamingClassifier {
    public R7ClassificationCursor startTransformer(R7ProcessingContext context, TransformerId transformerId) {
        Objects.requireNonNull(context, "context is required");
        Objects.requireNonNull(transformerId, "transformerId is required");
        if (context.topologyIndex().transformer(transformerId).isEmpty()) {
            throw new IllegalArgumentException("transformer is absent from the processing context topology");
        }
        return new R7ClassificationCursor(context, transformerId, null,
                context.firstMonth(), 0, false);
    }

    public R7ClassificationCursor startCircuit(R7ProcessingContext context, CircuitId circuitId) {
        Objects.requireNonNull(context, "context is required");
        Objects.requireNonNull(circuitId, "circuitId is required");
        if (context.topologyIndex().circuit(circuitId).isEmpty()) {
            throw new IllegalArgumentException("circuit is absent from the processing context topology");
        }
        return new R7ClassificationCursor(context, null, circuitId,
                context.firstMonth(), 0, false);
    }

    public R7ClassifiedPartition<TransformerMonthlyBalance> classify(
            TransformerBalancePartition partition, R7ClassificationCursor cursor) {
        Objects.requireNonNull(partition, "partition is required");
        requireCursor(partition.context(), partition.balance().month(), cursor);
        if (!partition.balance().transformerId().equals(cursor.transformerId()) || cursor.circuitId() != null) {
            throw new IllegalArgumentException("transformer partition does not match the cursor entity");
        }
        TransformerMonthlyBalance balance = partition.balance();
        EnergyClassificationService.ClassificationDecision decision = EnergyClassificationService.classifyBalance(
                balance.macroKwh(), balance.lossKwh(), balance.coverageFraction(), balance.qualityStatus(),
                balance.qualityFlags(), cursor.context().policy(), cursor.consecutiveAboveThreshold());
        return new R7ClassifiedPartition<>(EnergyClassificationService.withClassification(
                balance, decision.classification()), cursor.advance(decision.consecutiveMonths()));
    }

    public R7ClassifiedPartition<CircuitMonthlyBalance> classify(
            CircuitBalancePartition partition, R7ClassificationCursor cursor) {
        Objects.requireNonNull(partition, "partition is required");
        requireCursor(partition.context(), partition.balance().month(), cursor);
        if (!partition.balance().circuitId().equals(cursor.circuitId()) || cursor.transformerId() != null) {
            throw new IllegalArgumentException("circuit partition does not match the cursor entity");
        }
        CircuitMonthlyBalance balance = partition.balance();
        EnergyClassificationService.ClassificationDecision decision = EnergyClassificationService.classifyBalance(
                balance.macroKwh(), balance.lossKwh(), balance.coverageFraction(), balance.qualityStatus(),
                balance.qualityFlags(), cursor.context().policy(), cursor.consecutiveAboveThreshold());
        return new R7ClassifiedPartition<>(EnergyClassificationService.withClassification(
                balance, decision.classification()), cursor.advance(decision.consecutiveMonths()));
    }

    private static void requireCursor(R7ProcessingContext context, java.time.YearMonth month,
                                      R7ClassificationCursor cursor) {
        Objects.requireNonNull(cursor, "cursor is required");
        if (cursor.isComplete()) {
            throw new IllegalArgumentException("classification cursor is already complete");
        }
        if (cursor.context() != context) {
            throw new IllegalArgumentException("balance partition and cursor use different processing contexts");
        }
        if (!month.equals(cursor.nextMonth())) {
            throw new IllegalArgumentException("classify every month in order, including explicit missing-month partitions");
        }
    }
}
