package edu.icesi.smartgrid.ami.monolito;

import edu.icesi.smartgrid.ami.analitica.anual.*;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** R7 en la linea base: un solo proceso y un solo hilo recorren el historico completo, en orden. */
public final class AnalisisAnualSecuencial {
    private AnalisisAnualSecuencial() { }

    public static Map<String, Object> ejecutar(Path datos, Path telemetria, Path salida, int anio, long hastaBytes)
            throws IOException {
        var medicion = new Medicion();
        var red = TopologiaRed.desdeCsv(datos);
        ResumenAnual resumen;
        try (var fuente = Fuente.archivo(telemetria)) {
            long total = hastaBytes > 0 ? Math.min(hastaBytes, fuente.tamano()) : fuente.tamano();
            var agregador = new AgregadorTelemetria(anio);
            // se avanza por tramos solo para ir mostrando progreso; sigue siendo un recorrido secuencial
            for (var tramo : Fuente.partir(total, 1L << 30)) {
                agregador.resumen().unir(AgregadorTelemetria.procesar(fuente, tramo, anio));
                System.out.printf("monolito: %d%% (%d filas)%n", Math.round(100.0 * tramo.fin() / total),
                        agregador.resumen().filas);
            }
            resumen = agregador.resumen();
        }
        long lectura = System.nanoTime();
        var politica = CalculadoraBalanceAnual.politicaPorDefecto();
        var resultado = CalculadoraBalanceAnual.calcular(red, resumen, politica);
        var ejecucion = new LinkedHashMap<String, Object>();
        ejecucion.put("arquitectura", "monolito");
        ejecucion.put("procesos", 1);
        ejecucion.put("hilos", 1);
        ejecucion.put("segundosBalance", (System.nanoTime() - lectura) / 1e9);
        ejecucion.put("umbralPct", politica.lossThresholdPct().toPlainString());
        ejecucion.putAll(medicion.tomar());
        Path referencia = datos.resolve("balance_mensual_referencia.csv");
        var informe = ExportadorResultados.exportar(salida, red, resumen, resultado,
                Files.exists(referencia) ? referencia : null, ejecucion);
        System.out.println("monolito listo en " + ejecucion.get("segundos") + " s, resultados en " + salida);
        return informe;
    }
}
