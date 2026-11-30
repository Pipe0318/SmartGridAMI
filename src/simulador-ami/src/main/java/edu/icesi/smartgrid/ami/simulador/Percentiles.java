package edu.icesi.smartgrid.ami.simulador;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Latencias en milisegundos y sus percentiles (metodo del rango mas cercano). */
public final class Percentiles {
    private float[] valores = new float[1024];
    private int n;

    public synchronized void agregar(double milisegundos) {
        if (n == valores.length) valores = Arrays.copyOf(valores, n * 2);
        valores[n++] = (float) milisegundos;
    }

    public synchronized Map<String, Object> resumen() {
        var salida = new LinkedHashMap<String, Object>();
        salida.put("muestras", n);
        if (n == 0) return salida;
        float[] ordenados = Arrays.copyOf(valores, n);
        Arrays.sort(ordenados);
        double suma = 0;
        for (float v : ordenados) suma += v;
        salida.put("mediaMs", redondear(suma / n));
        salida.put("p50Ms", redondear(percentil(ordenados, 50)));
        salida.put("p95Ms", redondear(percentil(ordenados, 95)));
        salida.put("p99Ms", redondear(percentil(ordenados, 99)));
        salida.put("maxMs", redondear(ordenados[n - 1]));
        return salida;
    }

    /** @return fraccion de muestras que no superan el limite */
    public synchronized double fraccionBajo(double limiteMs) {
        int cuantas = 0;
        for (int i = 0; i < n; i++) if (valores[i] <= limiteMs) cuantas++;
        return n == 0 ? 0 : (double) cuantas / n;
    }

    static double percentil(float[] ordenados, double p) {
        int indice = (int) Math.ceil(p / 100 * ordenados.length) - 1;
        return ordenados[Math.max(0, Math.min(ordenados.length - 1, indice))];
    }

    private static double redondear(double v) { return Math.round(v * 100) / 100.0; }
}
