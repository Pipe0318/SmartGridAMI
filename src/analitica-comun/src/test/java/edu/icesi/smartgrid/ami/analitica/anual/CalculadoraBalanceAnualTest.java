package edu.icesi.smartgrid.ami.analitica.anual;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.icesi.smartgrid.ami.analitica.r7.EnergyClassification;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CalculadoraBalanceAnualTest {
    @TempDir Path carpeta;

    private static final TopologiaRed RED = new TopologiaRed(
            List.of(new TopologiaRed.Circuito("MT-01", "Norte", "S", "Zona 1", 13.2)),
            List.of(new TopologiaRed.Transformador("T-1", "MT-01", "MACRO-T-1", 75, 3.4, -76.5, "B")),
            List.of(new TopologiaRed.Medidor("SM-1", "T-1", "Residencial", 3.4, -76.5, 3),
                    new TopologiaRed.Medidor("SM-2", "T-1", "Residencial", 3.4, -76.5, 3)));

    /** Mes completo (una lectura cada 30 s). El macro registra lo de los dos medidores mas la perdida. */
    private void mes(StringBuilder texto, int mes, double pasoMacro) {
        var formato = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        var inicio = LocalDateTime.of(2025, mes, 1, 0, 0);
        int lecturas = inicio.toLocalDate().lengthOfMonth() * 2880;
        String[] ids = {"SM-1", "SM-2", "MACRO-T-1"};
        double[] pasos = {0.01, 0.01, pasoMacro};
        for (int d = 0; d < 3; d++) {
            for (int i = 0; i < lecturas; i++) {
                texto.append(ids[d]).append(",T-1,").append(formato.format(inicio.plusSeconds(30L * i)))
                        .append(",120.0,1.2,")
                        .append(String.format(Locale.ROOT, "%.4f", mes * 100_000 + i * pasos[d])).append(",NORMAL\n");
            }
        }
    }

    @Test
    void perdidaIgualAMacroMenosMedidoresYCriticoSiSeSostiene() throws IOException {
        var texto = new StringBuilder();
        mes(texto, 1, 0.0206);   // (0.0206 - 0.02) / 0.0206 = 2.91 %  -> normal
        mes(texto, 2, 0.025);    // 20 %  -> primera vez: en observacion
        mes(texto, 3, 0.025);    // 20 %  -> segunda seguida: critico
        Path archivo = carpeta.resolve("t.csv");
        Files.writeString(archivo, texto);
        try (var fuente = Fuente.archivo(archivo)) {
            var resumen = AgregadorTelemetria.procesar(fuente, new Fuente.Rango(0, 0, fuente.tamano()), 2025);
            var r = CalculadoraBalanceAnual.calcular(RED, resumen, CalculadoraBalanceAnual.politicaPorDefecto());
            var filas = r.transformerBalances();
            assertEquals(12, filas.size());
            assertEquals("2.91", filas.get(0).lossPct().toPlainString());
            assertEquals(EnergyClassification.NORMAL, filas.get(0).classification());
            assertEquals("20.00", filas.get(1).lossPct().toPlainString());
            assertEquals(EnergyClassification.WATCH, filas.get(1).classification());
            assertEquals(EnergyClassification.CRITICAL, filas.get(2).classification());
            assertEquals(EnergyClassification.NOT_EVALUABLE, filas.get(3).classification());   // abril no tiene datos
            assertEquals(12, r.circuitBalances().size());
            assertEquals("20.00", r.circuitBalances().get(2).lossPct().toPlainString());
        }
    }
}
