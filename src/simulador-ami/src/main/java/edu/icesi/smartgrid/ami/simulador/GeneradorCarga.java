package edu.icesi.smartgrid.ami.simulador;

import edu.icesi.smartgrid.ami.contratos.Acuse;
import edu.icesi.smartgrid.ami.contratos.Datagrama;
import edu.icesi.smartgrid.ami.contratos.IRecepcionDatagramasPrx;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Emite datagramas R12 concurrentemente contra cualquiera de las dos arquitecturas (las dos
 * exponen IRecepcionDatagramas). La politica de reintentos del cliente es la misma para ambas,
 * asi la comparacion de mensajes perdidos es justa.
 */
public final class GeneradorCarga {
    public record Configuracion(String corrida, int segundos, long mensajes, int tasaPorSegundo, int enVuelo,
                                double fraccionCriticos, int reintentos, int esperaReintentoMs) { }

    private static final String[] CRITICOS = {"VOLTAGE_SAG", "OVERLOAD", "LAST_GASP", "TAMPER"};

    private final IRecepcionDatagramasPrx destino;
    private final List<Dispositivo> dispositivos;
    private final Configuracion config;
    private final ScheduledExecutorService reloj = Executors.newScheduledThreadPool(2);

    final Percentiles latencia = new Percentiles();
    /** idMensaje -> instante de envio, solo para criticos: sirve para medir la notificacion al operador */
    final Map<String, Long> envioCriticos = new ConcurrentHashMap<>();
    private final AtomicLong generados = new AtomicLong();
    private final AtomicLong persistidos = new AtomicLong();
    private final AtomicLong duplicados = new AtomicLong();
    private final AtomicLong rechazados = new AtomicLong();
    private final AtomicLong perdidos = new AtomicLong();
    private final AtomicLong reintentados = new AtomicLong();
    private final AtomicLong criticosEnviados = new AtomicLong();
    private final AtomicLong criticosConfirmados = new AtomicLong();
    private final Map<String, AtomicLong> errores = new ConcurrentHashMap<>();
    private final Map<Long, AtomicLong> confirmadosPorSegundo = new ConcurrentSkipListMap<>();

    public GeneradorCarga(IRecepcionDatagramasPrx destino, List<Dispositivo> dispositivos, Configuracion config) {
        this.destino = destino;
        this.dispositivos = dispositivos;
        this.config = config;
    }

    public Map<String, Object> ejecutar() throws InterruptedException {
        var azar = new Random(config.corrida().hashCode());
        var cupos = new Semaphore(config.enVuelo());
        long inicio = System.nanoTime();
        long limite = config.segundos() > 0 ? inicio + config.segundos() * 1_000_000_000L : Long.MAX_VALUE;
        long total = config.mensajes() > 0 ? config.mensajes() : Long.MAX_VALUE;
        double intervalo = config.tasaPorSegundo() > 0 ? 1e9 / config.tasaPorSegundo() : 0;

        for (long i = 0; i < total && System.nanoTime() < limite; i++) {
            if (intervalo > 0) {
                long objetivo = inicio + (long) (i * intervalo);
                long falta = objetivo - System.nanoTime();
                if (falta > 1_000_000) TimeUnit.NANOSECONDS.sleep(falta);
            }
            cupos.acquire();   // tope de mensajes en vuelo: el cliente no acumula sin limite
            var dispositivo = dispositivos.get((int) (i % dispositivos.size()));
            boolean critico = azar.nextDouble() < config.fraccionCriticos();
            String evento = critico ? CRITICOS[azar.nextInt(CRITICOS.length)] : "NORMAL";
            String id = config.corrida() + '-' + i;
            var datagrama = new Datagrama(id, dispositivo.tipo.name(), dispositivo.siguiente(evento).comoTrama());
            generados.incrementAndGet();
            long enviado = System.nanoTime();
            if (critico) {
                criticosEnviados.incrementAndGet();
                envioCriticos.put(id, enviado);
            }
            enviar(datagrama, critico, enviado, 0, inicio, cupos);
        }
        long finGeneracion = System.nanoTime();
        // esperar a que respondan (o se agoten) todos los pendientes
        cupos.tryAcquire(config.enVuelo(), 180, TimeUnit.SECONDS);
        long fin = System.nanoTime();
        reloj.shutdownNow();

        double segundos = (fin - inicio) / 1e9;
        long confirmados = persistidos.get() + duplicados.get();
        var salida = new LinkedHashMap<String, Object>();
        salida.put("corrida", config.corrida());
        // hora de pared del arranque, para cruzar la serie por segundo con las fallas inyectadas
        salida.put("inicioEpochMs", System.currentTimeMillis() - (System.nanoTime() - inicio) / 1_000_000);
        salida.put("configuracion", config);
        salida.put("generados", generados.get());
        salida.put("persistidos", persistidos.get());
        salida.put("duplicados", duplicados.get());
        salida.put("rechazados", rechazados.get());
        salida.put("perdidos", perdidos.get());
        salida.put("sinRespuesta", generados.get() - confirmados - rechazados.get() - perdidos.get());
        salida.put("reintentos", reintentados.get());
        salida.put("criticosEnviados", criticosEnviados.get());
        salida.put("criticosConfirmados", criticosConfirmados.get());
        salida.put("segundos", Math.round(segundos * 1000) / 1000.0);
        salida.put("segundosGenerando", Math.round((finGeneracion - inicio) / 1e6) / 1000.0);
        salida.put("throughputConfirmado", Math.round(confirmados / segundos * 10) / 10.0);
        salida.put("tasaExitoPct", generados.get() == 0 ? 0 : Math.round(confirmados * 100000.0 / generados.get()) / 1000.0);
        salida.put("latencia", latencia.resumen());
        salida.put("fraccionBajo10s", latencia.fraccionBajo(10_000));
        var porError = new TreeMap<String, Long>();
        errores.forEach((k, v) -> porError.put(k, v.get()));
        salida.put("errores", porError);
        salida.put("confirmadosPorSegundo", confirmadosPorSegundo.entrySet().stream()
                .map(e -> new long[]{e.getKey(), e.getValue().get()}).toList());
        return salida;
    }

    private void enviar(Datagrama d, boolean critico, long enviado, int intento, long inicio, Semaphore cupos) {
        CompletableFuture<Acuse> futuro;
        try {
            futuro = destino.recibirAsync(d);
        } catch (com.zeroc.Ice.LocalException e) {
            futuro = CompletableFuture.failedFuture(e);
        }
        futuro.whenComplete((acuse, error) -> {
            if (error == null) {
                long ahora = System.nanoTime();
                latencia.agregar((ahora - enviado) / 1e6);
                switch (acuse.estado) {
                    case "PERSISTIDO" -> persistidos.incrementAndGet();
                    case "DUPLICADO" -> duplicados.incrementAndGet();
                    default -> rechazados.incrementAndGet();
                }
                if (!acuse.estado.equals("RECHAZADO")) {
                    if (critico) criticosConfirmados.incrementAndGet();
                    confirmadosPorSegundo.computeIfAbsent((ahora - inicio) / 1_000_000_000L, k -> new AtomicLong())
                            .incrementAndGet();
                }
                cupos.release();
                return;
            }
            Throwable causa = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            errores.computeIfAbsent(causa.getClass().getSimpleName(), k -> new AtomicLong()).incrementAndGet();
            if (intento < config.reintentos()) {
                reintentados.incrementAndGet();
                long espera = (long) config.esperaReintentoMs() * (1L << Math.min(intento, 5));
                reloj.schedule(() -> enviar(d, critico, enviado, intento + 1, inicio, cupos), espera, TimeUnit.MILLISECONDS);
            } else {
                perdidos.incrementAndGet();
                cupos.release();
            }
        });
    }
}
