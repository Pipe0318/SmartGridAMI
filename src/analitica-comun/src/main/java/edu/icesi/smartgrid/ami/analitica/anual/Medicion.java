package edu.icesi.smartgrid.ami.analitica.anual;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.util.LinkedHashMap;
import java.util.Map;

/** Tiempo de pared, CPU del proceso y pico de memoria heap, igual para las dos arquitecturas. */
public final class Medicion {
    private final long inicio = System.nanoTime();
    private final long cpuInicial = cpuNanos();

    public Map<String, Object> tomar() {
        var salida = new LinkedHashMap<String, Object>();
        salida.put("segundos", redondear((System.nanoTime() - inicio) / 1e9));
        salida.put("cpuSegundos", redondear((cpuNanos() - cpuInicial) / 1e9));
        long pico = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP)
                .mapToLong(p -> p.getPeakUsage().getUsed()).sum();
        salida.put("memoriaHeapPicoMb", pico / (1024 * 1024));
        return salida;
    }

    private static long cpuNanos() {
        var so = ManagementFactory.getOperatingSystemMXBean();
        return so instanceof com.sun.management.OperatingSystemMXBean sun ? sun.getProcessCpuTime() : 0;
    }

    private static double redondear(double v) { return Math.round(v * 1000) / 1000.0; }
}
