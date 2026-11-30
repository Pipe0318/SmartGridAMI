package edu.icesi.smartgrid.ami.distribuida.ingesta;

import edu.icesi.smartgrid.ami.contratos.Acuse;
import edu.icesi.smartgrid.ami.contratos.Datagrama;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Cola de tareas AMI (Producer-Consumer). Es acotada a proposito: cuando se llena se rechaza
 * de una y el gateway manda el datagrama a otra replica (contrapresion en vez de quedarse sin memoria).
 */
public final class ColaTareasAmi {
    public record Tarea(Datagrama datagrama, CompletableFuture<Acuse> acuse) { }

    private final BlockingQueue<Tarea> cola;
    private final int capacidad;
    private final AtomicLong rechazadas = new AtomicLong();

    public ColaTareasAmi(int capacidad) {
        this.capacidad = capacidad;
        this.cola = new ArrayBlockingQueue<>(capacidad);
    }

    /** @return false si no hay cupo */
    public boolean ofrecer(Tarea tarea) {
        boolean entro = cola.offer(tarea);
        if (!entro) rechazadas.incrementAndGet();
        return entro;
    }

    /** Espera la primera tarea y se lleva de una vez las que ya estaban encoladas. */
    public List<Tarea> tomarLote(int maximo, long esperaMs) throws InterruptedException {
        var primera = cola.poll(esperaMs, TimeUnit.MILLISECONDS);
        if (primera == null) return List.of();
        var lote = new ArrayList<Tarea>(maximo);
        lote.add(primera);
        cola.drainTo(lote, maximo - 1);
        return lote;
    }

    public int tamano() { return cola.size(); }
    public int capacidad() { return capacidad; }
    public long rechazadas() { return rechazadas.get(); }
}
