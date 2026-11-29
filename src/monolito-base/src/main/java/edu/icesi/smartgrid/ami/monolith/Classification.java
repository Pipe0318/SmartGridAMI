package edu.icesi.smartgrid.ami.monolith;

public record Classification(boolean event, String category, Integer priority, OperationalState state, boolean recognized) {
    public Classification {
        Validation.required(state,"state");
        if(event && (category==null || category.isBlank())) throw new IllegalArgumentException("categoria requerida");
        if(priority!=null && (priority<1 || priority>4)) throw new IllegalArgumentException("prioridad fuera de rango demo");
        if(!event && (category!=null || priority!=null)) throw new IllegalArgumentException("lectura sin alarma");
    }
}
