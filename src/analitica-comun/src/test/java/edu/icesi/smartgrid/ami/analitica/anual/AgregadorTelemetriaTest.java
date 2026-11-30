package edu.icesi.smartgrid.ami.analitica.anual;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AgregadorTelemetriaTest {
    @TempDir Path carpeta;

    /** Dos medidores, dos meses, con algunos eventos. El contador sube 0.01 kWh por lectura. */
    private Path generar() throws IOException {
        var texto = new StringBuilder("meter_id,transformer_id,timestamp,voltaje_rms,potencia_activa_kw,energia_acumulada_kwh,codigo_evento\n");
        var formato = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (int mes = 1; mes <= 2; mes++) {
            for (String medidor : new String[]{"SM-0001", "MACRO-T-101"}) {
                var inicio = LocalDateTime.of(2025, mes, 1, 0, 0);
                for (int i = 0; i < 500; i++) {
                    double kwh = (mes - 1) * 1000 + 100 + i * 0.01;
                    String evento = i == 250 ? "TAMPER" : "NORMAL";
                    texto.append(medidor).append(",T-101,").append(formato.format(inicio.plusSeconds(30L * i)))
                            .append(String.format(Locale.ROOT, ",120.1,1.200,%.2f,", kwh)).append(evento).append('\n');
                }
            }
        }
        Path archivo = carpeta.resolve("telemetria.csv");
        Files.writeString(archivo, texto, StandardCharsets.UTF_8);
        return archivo;
    }

    @Test
    void partirElArchivoDaLoMismoQueRecorrerloSeguido() throws IOException {
        Path archivo = generar();
        try (var fuente = Fuente.archivo(archivo)) {
            var seguido = AgregadorTelemetria.procesar(fuente, new Fuente.Rango(0, 0, fuente.tamano()), 2025);
            assertEquals(2000, seguido.filas);
            assertEquals(0, seguido.filasInvalidas);
            // tamanos raros a proposito, para que los cortes caigan en cualquier parte de una linea
            for (long tamano : new long[]{97, 1000, 4096, 33_333, 100_000}) {
                var unido = new ResumenAnual(2025);
                for (var rango : Fuente.partir(fuente.tamano(), tamano))
                    unido.unir(ResumenAnual.deserializar(
                            AgregadorTelemetria.procesar(fuente, rango, 2025).serializar()));
                assertEquals(seguido.filas, unido.filas, "filas con particiones de " + tamano);
                assertEquals(0, unido.filasInvalidas);
                seguido.porMedidorMes.forEach((clave, esperado) -> {
                    var real = unido.porMedidorMes.get(clave);
                    assertEquals(esperado.muestras, real.muestras, clave);
                    assertEquals(esperado.energiaKwh(), real.energiaKwh(), 1e-9, clave);
                    assertEquals(esperado.incrementos, real.incrementos, 1e-6, clave);
                    assertEquals(0, real.desordenadas, clave);
                    assertEquals(esperado.eventos, real.eventos, clave);
                });
            }
        }
    }

    @Test
    void laEnergiaSaleDelContadorAcumulado() throws IOException {
        try (var fuente = Fuente.archivo(generar())) {
            var resumen = AgregadorTelemetria.procesar(fuente, new Fuente.Rango(0, 0, fuente.tamano()), 2025);
            var enero = resumen.porMedidorMes.get("SM-0001|01");
            assertEquals(499 * 0.01, enero.energiaKwh(), 1e-9);
            assertEquals(1L, enero.eventos.get("TAMPER"));
        }
    }
}
