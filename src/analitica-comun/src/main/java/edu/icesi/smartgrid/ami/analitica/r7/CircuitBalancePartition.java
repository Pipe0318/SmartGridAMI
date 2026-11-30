package edu.icesi.smartgrid.ami.analitica.r7;

import java.util.Objects;

/** One circuit-month result tied to the exact immutable processing context that produced it. */
public final class CircuitBalancePartition {
    private final R7ProcessingContext context;
    private final CircuitMonthlyBalance balance;

    CircuitBalancePartition(R7ProcessingContext context, CircuitMonthlyBalance balance) {
        this.context = Objects.requireNonNull(context, "context is required");
        this.balance = Objects.requireNonNull(balance, "balance is required");
        if (balance.month().isBefore(context.firstMonth()) || balance.month().isAfter(context.lastMonth())
                || context.topologyIndex().circuit(balance.circuitId()).isEmpty()) {
            throw new IllegalArgumentException("circuit balance is outside its context topology or period");
        }
    }

    public R7ProcessingContext context() { return context; }
    public CircuitMonthlyBalance balance() { return balance; }
}
