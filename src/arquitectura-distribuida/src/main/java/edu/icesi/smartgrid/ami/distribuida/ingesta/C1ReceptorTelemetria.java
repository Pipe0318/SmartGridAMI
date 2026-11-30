package edu.icesi.smartgrid.ami.distribuida.ingesta;

import com.zeroc.Ice.Current;
import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.contratos.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * C1. Receptor de telemetria. Recibe (IRecepcionDatagramas), encola, y desde los hilos del pool
 * coordina C2 (IExtraccionAMI), C3 (IClasificacionEventos) y C4 (IAlmacenamientoTelemetria).
 * El acuse solo sale cuando C4 confirmo el commit.
 */
public final class C1ReceptorTelemetria implements IRecepcionDatagramas {
    private final String nombre;
    private final IExtraccionAMI c2;
    private final IClasificacionEventos c3;
    private final IAlmacenamientoTelemetriaPrx telemetria;   // C4
    private final ColaTareasAmi cola;
    private final AtomicLong recibidos = new AtomicLong();
    private final AtomicLong confirmados = new AtomicLong();
    private final AtomicLong fallidos = new AtomicLong();
    private final AtomicLong reintentosC4 = new AtomicLong();
    private final long esperaC4Nanos = Entorno.entero("AMI_C4_ESPERA_MS", 20_000) * 1_000_000L;

    public C1ReceptorTelemetria(String nombre, IExtraccionAMI c2, IClasificacionEventos c3,
            IAlmacenamientoTelemetriaPrx telemetria, ColaTareasAmi cola) {
        this.nombre = nombre;
        this.c2 = c2;
        this.c3 = c3;
        this.telemetria = telemetria;
        this.cola = cola;
    }

    @Override
    public CompletionStage<Acuse> recibirAsync(Datagrama datagrama, Current actual) throws CapacidadAgotada {
        var acuse = new CompletableFuture<Acuse>();
        if (!cola.ofrecer(new ColaTareasAmi.Tarea(datagrama, acuse)))
            throw new CapacidadAgotada("Cola llena en " + nombre);
        recibidos.incrementAndGet();
        return acuse;
    }

    /**
     * Consumidor de la cola: lo ejecutan los hilos del gestor. Las lecturas sin evento las guarda C2
     * apenas las extrae; las que traen alarma pasan por C3 y C1 las guarda junto con su evento.
     * Las dos escrituras salen en paralelo y cada acuse espera su propio commit.
     */
    public void procesar(List<ColaTareasAmi.Tarea> tareas) {
        var normales = new Parte(tareas.size());
        var conEvento = new Parte(16);
        for (var tarea : tareas) {
            var d = tarea.datagrama();
            try {
                DecodificadorR12.identificador(d.idMensaje, "idMensaje");
                var lectura = c2.extraer(d.trama);
                var k = c3.clasificar(lectura);
                String fecha = DecodificadorR12.FORMATO.format(lectura.fechaHora());
                var datos = new Lectura(d.idMensaje, d.origen, lectura.medidorId(), lectura.transformadorId(), fecha,
                        lectura.voltajeRms(), lectura.potenciaActivaKw(), lectura.energiaAcumuladaKwh(), lectura.codigoEvento());
                var evento = new Evento(k.esEvento(), d.idMensaje, lectura.medidorId(), lectura.transformadorId(),
                        k.codigo(), k.categoria(), k.prioridad(), k.estado().name(), fecha, d.origen);
                var parte = k.esEvento() ? conEvento : normales;
                parte.registros.add(new RegistroLectura(datos, evento, k.estado().name()));
                parte.tareas.add(tarea);
            } catch (IllegalArgumentException e) {
                tarea.acuse().complete(new Acuse(d.idMensaje, RepositorioAmi.RECHAZADO, e.getMessage()));
            }
        }
        var eventosGuardados = conEvento.registros.isEmpty() ? null : guardarConEvento(conEvento.registros);
        if (!normales.registros.isEmpty())
            responder(normales, c2.almacenar(normales.registros), () -> c2.almacenar(normales.registros));
        if (eventosGuardados != null)
            responder(conEvento, eventosGuardados, () -> guardarConEvento(conEvento.registros));
    }

    private record Parte(List<RegistroLectura> registros, List<ColaTareasAmi.Tarea> tareas) {
        Parte(int tamano) { this(new ArrayList<>(tamano), new ArrayList<>(tamano)); }
    }

    private CompletableFuture<Acuse[]> guardarConEvento(List<RegistroLectura> registros) {
        try { return telemetria.almacenarLecturasAsync(registros.toArray(RegistroLectura[]::new)); }
        catch (com.zeroc.Ice.LocalException e) { return CompletableFuture.failedFuture(e); }
    }

    /**
     * Espera el commit. Si C4 esta caido, el lote se queda en este hilo y se reintenta con espera
     * creciente: mientras tanto la cola se va llenando y eso frena a quien envia. Reintentar es
     * seguro porque C4 descarta los repetidos.
     */
    private void responder(Parte parte, CompletableFuture<Acuse[]> guardado, Supplier<CompletableFuture<Acuse[]>> otraVez) {
        long limite = System.nanoTime() + esperaC4Nanos;
        long pausa = 200;
        while (true) {
            try {
                var acuses = guardado.join();
                for (int i = 0; i < parte.tareas.size(); i++) parte.tareas.get(i).acuse().complete(acuses[i]);
                confirmados.addAndGet(parte.tareas.size());
                return;
            } catch (CompletionException | com.zeroc.Ice.LocalException e) {
                if (System.nanoTime() + pausa * 1_000_000 > limite || !dormir(pausa)) break;
                reintentosC4.incrementAndGet();
                pausa = Math.min(pausa * 2, 2000);
                guardado = otraVez.get();
            }
        }
        // no se confirma nada: quien envio puede reintentar
        fallidos.addAndGet(parte.tareas.size());
        parte.tareas.forEach(t -> t.acuse().completeExceptionally(new ServicioNoDisponible("C4 no disponible")));
    }

    private static boolean dormir(long milisegundos) {
        try {
            Thread.sleep(milisegundos);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** IIngresoReportesCampo: reporte que llega desde la aplicacion de campo; lo registra C3. */
    public Acuse reportar(RepositorioAmi.Reporte reporte) throws ServicioNoDisponible {
        return c3.registrarReporte(reporte);
    }

    @Override
    public String estadoNodo(Current actual) {
        return Json.escribir(Map.of("nodo", nombre, "recibidos", recibidos.get(), "confirmados", confirmados.get(),
                "fallidos", fallidos.get(), "enCola", cola.tamano(), "capacidad", cola.capacidad(),
                "rechazadosPorCapacidad", cola.rechazadas(), "reintentosHaciaC4", reintentosC4.get()));
    }
}
