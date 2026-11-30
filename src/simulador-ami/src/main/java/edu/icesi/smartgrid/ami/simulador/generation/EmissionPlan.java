package edu.icesi.smartgrid.ami.simulador.generation;

/** Exact cardinality metadata for a lazy source, when known without consuming the source. */
public interface EmissionPlan {
    /** Number of source samples before scenario suppression. */
    long plannedSourceMessages();

    /** Samples intentionally omitted by a declared scenario schedule. */
    long intentionallySuppressedMessages();
}
