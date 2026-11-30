package edu.icesi.smartgrid.ami.distribuida.analitica;

import com.zeroc.Ice.Current;
import edu.icesi.smartgrid.ami.analitica.anual.*;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import edu.icesi.smartgrid.ami.contratos.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

/**
 * C8. Motor de balance y perdidas. Reparte el historico en particiones (patron Master-Worker):
 * los workers analiticos piden trabajo, devuelven su resumen y aqui se unen y se calcula R7.
 * Si un worker se cae, su particion vence y se la lleva otro.
 */
public final class C8MotorBalancePerdidas implements ICalculoBalanceEnergetico, ICoordinadorAnalitico {
    private static final int MAX_INTENTOS = 4;

    private record Asignacion(String worker, long venceNanos) { }

    private static final class Corrida {
        final String id = UUID.randomUUID().toString().substring(0, 8);
        final int anio;
        final Deque<Particion> pendientes = new ArrayDeque<>();
        final Map<Integer, Particion> todas = new HashMap<>();
        final Map<Integer, Asignacion> asignadas = new HashMap<>();
        final Map<Integer, Integer> intentos = new HashMap<>();
        final SortedMap<Integer, ResumenAnual> parciales = new TreeMap<>();
        final Map<String, long[]> workers = new TreeMap<>();   // {particiones, milisegundos}
        final CompletableFuture<Map<String, Object>> fin = new CompletableFuture<>();
        Medicion medicion;
        int reasignadas;
        String estado = "EN_CURSO";
        String error = "";
        Map<String, Object> informe;
        Corrida(int anio) { this.anio = anio; }
    }

    private final IConsultaHistoricaPrx historico;          // C4
    private final Callable<TopologiaRed> topologia;         // C6 (IConsultaTopologia)
    private final Path carpetaResultados;
    private final Path referencia;
    private final long bytesPorParticion;
    private final long plazoNanos;
    private Corrida corrida;
    private Path ultimos;
    private volatile boolean cerrando;

    public C8MotorBalancePerdidas(IConsultaHistoricaPrx historico, Callable<TopologiaRed> topologia,
            Path carpetaResultados, Path referencia, long bytesPorParticion, int plazoSegundos) {
        this.historico = historico;
        this.topologia = topologia;
        this.carpetaResultados = carpetaResultados;
        this.referencia = referencia;
        this.bytesPorParticion = bytesPorParticion;
        this.plazoNanos = plazoSegundos * 1_000_000_000L;
        Path anterior = carpetaResultados.resolve("balance_transformadores.csv");
        if (Files.exists(anterior)) ultimos = carpetaResultados;
    }

    @Override
    public String iniciarCalculo(int anio) throws Exception {
        return iniciar(anio, Long.MAX_VALUE);
    }

    public synchronized String iniciar(int anio, long hastaBytes) throws Exception {
        if (corrida != null && corrida.estado.equals("EN_CURSO"))
            throw new IllegalStateException("Ya hay un calculo en curso: " + corrida.id);
        var nueva = new Corrida(anio);
        for (var p : historico.particiones(bytesPorParticion)) {
            if (p.inicio >= hastaBytes) break;
            if (p.fin > hastaBytes) p.fin = hastaBytes;
            nueva.pendientes.add(p);
            nueva.todas.put(p.numero, p);
        }
        if (nueva.todas.isEmpty()) throw new IllegalStateException("El historico no tiene datos");
        corrida = nueva;
        return nueva.id;
    }

    public CompletableFuture<Map<String, Object>> esperar() {
        synchronized (this) { return corrida.fin; }
    }

    /** Avisa a los workers que ya no habra mas trabajo (modo de una sola corrida). */
    public void cerrar() { cerrando = true; }

    @Override
    public synchronized TrabajoAnalitico pedirTrabajo(String workerId, Current actual) {
        var vacio = new TrabajoAnalitico(false, cerrando, "", new Particion(0, 0, 0));
        if (corrida == null || !corrida.estado.equals("EN_CURSO")) return vacio;
        recuperarVencidas();
        var particion = corrida.pendientes.poll();
        if (particion == null) return vacio;
        if (corrida.medicion == null) corrida.medicion = new Medicion();   // el reloj arranca con el primer worker
        corrida.asignadas.put(particion.numero, new Asignacion(workerId, System.nanoTime() + plazoNanos));
        corrida.intentos.merge(particion.numero, 1, Integer::sum);
        corrida.workers.computeIfAbsent(workerId, k -> new long[2]);
        return new TrabajoAnalitico(true, false, corrida.id, particion);
    }

    private void recuperarVencidas() {
        long ahora = System.nanoTime();
        var vencidas = corrida.asignadas.entrySet().stream().filter(e -> e.getValue().venceNanos() - ahora < 0)
                .map(Map.Entry::getKey).toList();
        for (int numero : vencidas) devolver(numero, "plazo vencido");
    }

    private void devolver(int numero, String motivo) {
        corrida.asignadas.remove(numero);
        if (corrida.intentos.getOrDefault(numero, 0) >= MAX_INTENTOS) {
            corrida.estado = "FALLIDA";
            corrida.error = "Particion " + numero + ": " + motivo;
            corrida.fin.completeExceptionally(new IllegalStateException(corrida.error));
            return;
        }
        corrida.reasignadas++;
        corrida.pendientes.addFirst(corrida.todas.get(numero));
        System.out.println("C8: se reasigna la particion " + numero + " (" + motivo + ")");
    }

    @Override
    public synchronized void entregarResultado(String workerId, String id, int numero, byte[] estadisticas,
            long milisegundos, Current actual) {
        if (corrida == null || !corrida.id.equals(id) || !corrida.estado.equals("EN_CURSO")
                || corrida.parciales.containsKey(numero) || !corrida.todas.containsKey(numero)) return;   // repetido
        corrida.parciales.put(numero, ResumenAnual.deserializar(estadisticas));
        corrida.asignadas.remove(numero);
        corrida.pendientes.removeIf(p -> p.numero == numero);
        var datos = corrida.workers.computeIfAbsent(workerId, k -> new long[2]);
        datos[0]++;
        datos[1] += milisegundos;
        System.out.printf("C8: particion %d lista (%s, %d ms) %d/%d%n", numero, workerId, milisegundos,
                corrida.parciales.size(), corrida.todas.size());
        if (corrida.parciales.size() == corrida.todas.size()) {
            var terminada = corrida;
            Thread.ofPlatform().name("c8-consolidar").start(() -> consolidar(terminada));
        }
    }

    @Override
    public synchronized void reportarFallo(String workerId, String id, int numero, String motivo, Current actual) {
        if (corrida != null && corrida.id.equals(id) && corrida.estado.equals("EN_CURSO")
                && corrida.asignadas.containsKey(numero) && corrida.asignadas.get(numero).worker().equals(workerId))
            devolver(numero, motivo);
    }

    private void consolidar(Corrida c) {
        try {
            long antes = System.nanoTime();
            var total = new ResumenAnual(c.anio);
            c.parciales.values().forEach(total::unir);   // en orden de particion, igual que un recorrido seguido
            var red = topologia.call();
            var politica = CalculadoraBalanceAnual.politicaPorDefecto();
            var resultado = CalculadoraBalanceAnual.calcular(red, total, politica);
            var ejecucion = new LinkedHashMap<String, Object>();
            ejecucion.put("arquitectura", "distribuida");
            ejecucion.put("corrida", c.id);
            ejecucion.put("particiones", c.todas.size());
            ejecucion.put("bytesPorParticion", bytesPorParticion);
            ejecucion.put("reasignadas", c.reasignadas);
            var workers = new LinkedHashMap<String, Object>();
            synchronized (this) {
                c.workers.forEach((k, v) -> workers.put(k, Map.of("particiones", v[0], "milisegundos", v[1])));
            }
            ejecucion.put("workers", workers);
            ejecucion.put("segundosBalance", (System.nanoTime() - antes) / 1e9);
            ejecucion.put("umbralPct", politica.lossThresholdPct().toPlainString());
            var medida = c.medicion.tomar();
            ejecucion.put("segundos", medida.get("segundos"));
            ejecucion.put("cpuSegundosCoordinador", medida.get("cpuSegundos"));
            var informe = ExportadorResultados.exportar(carpetaResultados, red, total, resultado, referencia, ejecucion);
            synchronized (this) {
                c.informe = informe;
                c.estado = "COMPLETADA";
                ultimos = carpetaResultados;
            }
            System.out.println("C8: corrida " + c.id + " completada en " + medida.get("segundos") + " s");
            c.fin.complete(informe);
        } catch (Exception e) {
            synchronized (this) { c.estado = "FALLIDA"; c.error = String.valueOf(e.getMessage()); }
            c.fin.completeExceptionally(e);
        }
    }

    @Override
    public synchronized Map<String, Object> estadoCalculo() {
        if (corrida == null) return Map.of("estado", ultimos == null ? "SIN_CALCULOS" : "COMPLETADA");
        if (corrida.estado.equals("EN_CURSO")) recuperarVencidas();
        var salida = new LinkedHashMap<String, Object>();
        salida.put("corrida", corrida.id);
        salida.put("anio", corrida.anio);
        salida.put("estado", corrida.estado);
        salida.put("particiones", corrida.todas.size());
        salida.put("listas", corrida.parciales.size());
        salida.put("reasignadas", corrida.reasignadas);
        salida.put("workers", corrida.workers.keySet());
        if (!corrida.error.isEmpty()) salida.put("error", corrida.error);
        return salida;
    }

    /** Resultados ya calculados (por ejemplo el anio completo del servidor) para mostrar antes de la primera corrida. */
    synchronized void resultadosIniciales(Path carpeta) {
        if (ultimos == null && Files.exists(carpeta.resolve("balance_transformadores.csv"))) ultimos = carpeta;
    }

    @Override
    public synchronized Optional<Path> ultimosResultados() { return Optional.ofNullable(ultimos); }
}
