package edu.icesi.smartgrid.ami.distribuida.ingesta;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Gestor de hilos de procesamiento (Thread Pool): un numero fijo de hilos que consumen la cola. */
public final class GestorHilosProcesamiento implements AutoCloseable {
    private static final int LOTE = 200;

    private final ExecutorService hilos;
    private volatile boolean activo = true;

    public GestorHilosProcesamiento(int cantidad, ColaTareasAmi cola, Consumer<List<ColaTareasAmi.Tarea>> procesar) {
        var numero = new AtomicInteger();
        hilos = Executors.newFixedThreadPool(cantidad, r -> new Thread(r, "ami-proceso-" + numero.incrementAndGet()));
        for (int i = 0; i < cantidad; i++) {
            hilos.execute(() -> {
                while (activo || cola.tamano() > 0) {
                    try {
                        var lote = cola.tomarLote(LOTE, 100);
                        if (!lote.isEmpty()) procesar.accept(lote);
                    } catch (InterruptedException e) {
                        return;
                    } catch (RuntimeException e) {
                        System.err.println("Worker AMI: error procesando un lote: " + e);
                    }
                }
            });
        }
    }

    @Override
    public void close() {
        activo = false;
        hilos.shutdown();
        try {
            if (!hilos.awaitTermination(10, TimeUnit.SECONDS)) hilos.shutdownNow();
        } catch (InterruptedException e) { hilos.shutdownNow(); Thread.currentThread().interrupt(); }
    }
}
