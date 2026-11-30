package edu.icesi.smartgrid.ami.distribuida.gateway;

import com.zeroc.Ice.Current;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.contratos.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Servicio Gateway AMI (N4). Es un Proxy remoto: ofrece la misma interfaz IRecepcionDatagramas que
 * los workers, reparte por turnos entre las replicas, vigila cuales estan vivas y reintenta en otra
 * cuando una falla o esta llena. No guarda datos: la confirmacion sigue viniendo del worker.
 */
public final class ServicioGatewayAmi implements IRecepcionDatagramas, AutoCloseable {
    private static final class Replica {
        final IRecepcionDatagramasPrx proxy;
        final IRecepcionDatagramasPrx salud;      // conexion aparte: el ping no hace fila detras de los datos
        final AtomicInteger pingsFallidos = new AtomicInteger();
        final String nombre;
        volatile boolean disponible = true;
        volatile long caidaDesde;
        final AtomicLong enviados = new AtomicLong();
        final AtomicLong errores = new AtomicLong();
        Replica(String nombre, IRecepcionDatagramasPrx proxy) {
            this.nombre = nombre;
            this.proxy = proxy;
            this.salud = proxy.ice_connectionId("salud-" + nombre).ice_invocationTimeout(2000);
        }
    }

    private final List<Replica> replicas = new ArrayList<>();
    private final AtomicInteger turno = new AtomicInteger();
    private final AtomicLong reintentos = new AtomicLong();
    private final AtomicLong sinDestino = new AtomicLong();
    private final ScheduledExecutorService reloj = Executors.newSingleThreadScheduledExecutor();
    private final int pausaMs;

    public ServicioGatewayAmi(List<IRecepcionDatagramasPrx> workers, int chequeoMs, int pausaMs) {
        for (var w : workers) replicas.add(new Replica(w.ice_getEndpoints()[0].toString(), w));
        if (replicas.isEmpty()) throw new IllegalArgumentException("El gateway necesita al menos un worker");
        this.pausaMs = pausaMs;
        reloj.scheduleWithFixedDelay(this::vigilar, chequeoMs, chequeoMs, TimeUnit.MILLISECONDS);
    }

    private void vigilar() {
        for (var r : replicas) {
            r.salud.ice_pingAsync().whenComplete((ok, error) -> {
                if (error == null) {
                    r.pingsFallidos.set(0);
                    marcar(r, true, "ping");
                } else if (r.pingsFallidos.incrementAndGet() >= 2) {
                    marcar(r, false, "ping");
                }
            });
        }
    }

    private void marcar(Replica r, boolean viva, String origen) {
        if (r.disponible == viva) return;
        r.disponible = viva;
        if (viva) {
            System.out.printf("Gateway: %s disponible otra vez tras %d ms%n", r.nombre,
                    System.currentTimeMillis() - r.caidaDesde);
        } else {
            r.caidaDesde = System.currentTimeMillis();
            System.out.println("Gateway: " + r.nombre + " marcada como caida (" + origen + ")");
        }
    }

    @Override
    public CompletionStage<Acuse> recibirAsync(Datagrama datagrama, Current actual) {
        var respuesta = new CompletableFuture<Acuse>();
        intentar(datagrama, respuesta, 1);
        return respuesta;
    }

    private Replica siguiente() {
        int n = replicas.size();
        int inicio = Math.floorMod(turno.getAndIncrement(), n);
        for (int i = 0; i < n; i++) {
            var r = replicas.get((inicio + i) % n);
            if (r.disponible) return r;
        }
        return null;
    }

    private void intentar(Datagrama d, CompletableFuture<Acuse> respuesta, int intento) {
        var replica = siguiente();
        if (replica == null) {
            reintentarOFallar(d, respuesta, intento, new ServicioNoDisponible("No hay workers disponibles"));
            return;
        }
        replica.enviados.incrementAndGet();
        replica.proxy.recibirAsync(d).whenComplete((acuse, error) -> {
            if (error == null) {
                respuesta.complete(acuse);
                return;
            }
            Throwable causa = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            replica.errores.incrementAndGet();
            // conexion caida: se saca de la rotacion ya mismo, sin esperar el ping
            if (causa instanceof com.zeroc.Ice.SocketException || causa instanceof com.zeroc.Ice.ConnectTimeoutException
                    || causa instanceof com.zeroc.Ice.DNSException) marcar(replica, false, causa.getClass().getSimpleName());
            reintentarOFallar(d, respuesta, intento, causa);
        });
    }

    private void reintentarOFallar(Datagrama d, CompletableFuture<Acuse> respuesta, int intento, Throwable causa) {
        if (intento <= replicas.size() + 1) {
            reintentos.incrementAndGet();
            // si todas estan llenas conviene esperar un momento antes de volver a insistir
            long espera = causa instanceof CapacidadAgotada || causa instanceof ServicioNoDisponible
                    ? (long) pausaMs * intento : 0;
            if (espera == 0) intentar(d, respuesta, intento + 1);
            else reloj.schedule(() -> intentar(d, respuesta, intento + 1), espera, TimeUnit.MILLISECONDS);
            return;
        }
        sinDestino.incrementAndGet();
        respuesta.completeExceptionally(causa instanceof CapacidadAgotada c ? c
                : new ServicioNoDisponible("Ningun worker pudo procesar el datagrama"));
    }

    @Override
    public String estadoNodo(Current actual) {
        var lista = replicas.stream().map(r -> Map.of("replica", r.nombre, "disponible", r.disponible,
                "enviados", r.enviados.get(), "errores", r.errores.get())).toList();
        return Json.escribir(Map.of("nodo", "gateway-ami", "replicas", lista, "reintentos", reintentos.get(),
                "sinDestino", sinDestino.get()));
    }

    @Override
    public void close() { reloj.shutdownNow(); }
}
