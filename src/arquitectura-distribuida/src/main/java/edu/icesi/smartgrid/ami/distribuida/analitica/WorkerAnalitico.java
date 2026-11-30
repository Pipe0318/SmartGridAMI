package edu.icesi.smartgrid.ami.distribuida.analitica;

import edu.icesi.smartgrid.ami.analitica.anual.AgregadorTelemetria;
import edu.icesi.smartgrid.ami.analitica.anual.Fuente;
import edu.icesi.smartgrid.ami.analitica.anual.Medicion;
import edu.icesi.smartgrid.ami.contratos.ICoordinadorAnaliticoPrx;
import edu.icesi.smartgrid.ami.contratos.TrabajoAnalitico;
import edu.icesi.smartgrid.ami.comun.Json;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;

/** Worker analitico: pide una particion a C8, la resume y devuelve el resultado. Puede haber N. */
public final class WorkerAnalitico {
    private final String nombre;
    private final ICoordinadorAnaliticoPrx coordinador;
    private final Callable<Fuente> fuentes;
    private final int anio;

    public WorkerAnalitico(String nombre, ICoordinadorAnaliticoPrx coordinador, Callable<Fuente> fuentes, int anio) {
        this.nombre = nombre;
        this.coordinador = coordinador;
        this.fuentes = fuentes;
        this.anio = anio;
    }

    /** Corre con varios hilos hasta que el coordinador avise que termino. */
    public void ejecutar(int hilos) throws Exception {
        var medicion = new Medicion();
        var particiones = new AtomicLong();
        var lista = new ArrayList<Thread>();
        for (int i = 0; i < hilos; i++) {
            String id = hilos == 1 ? nombre : nombre + "-h" + i;
            lista.add(Thread.ofPlatform().name(id).start(() -> ciclo(id, particiones)));
        }
        for (var hilo : lista) hilo.join();
        var resumen = medicion.tomar();
        resumen.put("worker", nombre);
        resumen.put("hilos", hilos);
        resumen.put("particiones", particiones.get());
        System.out.println("METRICAS " + Json.escribir(resumen));
    }

    private void ciclo(String id, AtomicLong particiones) {
        boolean conectado = false;
        int fallosSeguidos = 0;
        try (var fuente = fuentes.call()) {
            while (!Thread.currentThread().isInterrupted()) {
                TrabajoAnalitico trabajo;
                try {
                    trabajo = coordinador.pedirTrabajo(id);
                    conectado = true;
                    fallosSeguidos = 0;
                } catch (com.zeroc.Ice.LocalException e) {
                    // antes de conectar se espera; si ya habia trabajado y C8 desaparece, se sale
                    if (++fallosSeguidos > (conectado ? 10 : 600)) return;
                    Thread.sleep(500);
                    continue;
                }
                if (trabajo.terminado) return;
                if (!trabajo.hayTrabajo) { Thread.sleep(300); continue; }
                var p = trabajo.rango;
                long inicio = System.currentTimeMillis();
                try {
                    var resumen = AgregadorTelemetria.procesar(fuente, new Fuente.Rango(p.numero, p.inicio, p.fin), anio);
                    coordinador.entregarResultado(id, trabajo.corrida, p.numero, resumen.serializar(),
                            System.currentTimeMillis() - inicio);
                    particiones.incrementAndGet();
                } catch (Exception e) {
                    System.err.println(id + ": fallo la particion " + p.numero + " - " + e.getMessage());
                    try { coordinador.reportarFallo(id, trabajo.corrida, p.numero, String.valueOf(e.getMessage())); }
                    catch (com.zeroc.Ice.LocalException ignorada) { /* la particion vence sola */ }
                    Thread.sleep(1000);
                }
            }
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (Exception e) { System.err.println(id + " se detiene: " + e.getMessage()); }
    }
}
