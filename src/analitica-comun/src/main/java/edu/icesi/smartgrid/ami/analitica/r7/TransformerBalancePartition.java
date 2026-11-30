package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

/** One transformer-month result tied to the exact immutable processing context that produced it. */
public final class TransformerBalancePartition {
    private final R7ProcessingContext context;
    private final TransformerMonthlyBalance balance;

    TransformerBalancePartition(R7ProcessingContext context, TransformerMonthlyBalance balance) {
        this.context = Objects.requireNonNull(context, "context is required");
        this.balance = Objects.requireNonNull(balance, "balance is required");
        if (balance.month().isBefore(context.firstMonth()) || balance.month().isAfter(context.lastMonth())
                || context.topologyIndex().transformer(balance.transformerId()).isEmpty()
                || !context.topologyIndex().transformer(balance.transformerId()).orElseThrow()
                .circuitId().equals(balance.circuitId())) {
            throw new IllegalArgumentException("transformer balance is outside its context topology or period");
        }
    }

    public R7ProcessingContext context() { return context; }
    public TransformerMonthlyBalance balance() { return balance; }
}
