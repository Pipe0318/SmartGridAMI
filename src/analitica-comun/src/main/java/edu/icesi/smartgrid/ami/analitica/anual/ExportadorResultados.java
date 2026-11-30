package edu.icesi.smartgrid.ami.analitica.anual;

import edu.icesi.smartgrid.ami.analitica.r7.*;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Escribe los resultados del anio en CSV (para el informe, C9 y la carga en la base) y un resumen JSON. */
public final class ExportadorResultados {
    private ExportadorResultados() { }

    public static Map<String, Object> exportar(Path carpeta, TopologiaRed red, ResumenAnual resumen,
            R7Result resultado, Path referencia, Map<String, Object> ejecucion) throws IOException {
        Files.createDirectories(carpeta);
        try (var out = csv(carpeta.resolve("balance_transformadores.csv"),
                "mes,circuit_id,transformer_id,energia_macromedidor_kwh,energia_medidores_kwh,perdida_kwh,"
                        + "porcentaje_perdidas,cobertura,calidad,clasificacion,banderas")) {
            for (var b : resultado.transformerBalances())
                fila(out, b.month(), b.circuitId().value(), b.transformerId().value(), b.macroKwh(), b.smartKwh(),
                        b.lossKwh(), b.lossPct(), b.coverageFraction(), b.qualityStatus(), b.classification(),
                        banderas(b.qualityFlags()));
        }
        try (var out = csv(carpeta.resolve("balance_circuitos.csv"),
                "mes,circuit_id,energia_macromedidores_kwh,energia_medidores_kwh,perdida_kwh,porcentaje_perdidas,"
                        + "cobertura,calidad,clasificacion,banderas")) {
            for (var b : resultado.circuitBalances())
                fila(out, b.month(), b.circuitId().value(), b.macroKwh(), b.smartKwh(), b.lossKwh(), b.lossPct(),
                        b.coverageFraction(), b.qualityStatus(), b.classification(), banderas(b.qualityFlags()));
        }
        var dispositivos = red.dispositivos();
        try (var out = csv(carpeta.resolve("consumo_medidores.csv"),
                "meter_id,transformer_id,mes,energia_kwh,energia_por_potencia_kwh,muestras,descensos,desordenadas")) {
            for (var e : resumen.porMedidorMes.values())
                fila(out, e.medidor, e.transformador, String.format(Locale.ROOT, "%d-%02d", resumen.anio, e.mes),
                        redondear(e.energiaKwh()),
                        redondear(e.sumaPotencia * CalculadoraBalanceAnual.SEGUNDOS_ENTRE_LECTURAS / 3600.0),
                        e.muestras, e.descensos, e.desordenadas);
        }
        // calidad y continuidad por transformador y mes, con lo que reportan sus medidores
        var calidad = new TreeMap<String, long[]>();
        for (var e : resumen.porMedidorMes.values()) {
            if (!dispositivos.containsKey(e.medidor)) continue;
            var total = calidad.computeIfAbsent(dispositivos.get(e.medidor) + ","
                    + String.format(Locale.ROOT, "%d-%02d", resumen.anio, e.mes), k -> new long[4]);
            total[0] += e.muestras;
            total[1] += e.fueraTension;
            total[2] += e.eventos.getOrDefault("LAST_GASP", 0L) + e.eventos.getOrDefault("POWER_OUTAGE", 0L);
            total[3] += e.eventos.getOrDefault("TAMPER", 0L) + e.eventos.getOrDefault("TAMPER_ALARM", 0L);
        }
        try (var out = csv(carpeta.resolve("calidad_transformadores.csv"),
                "transformer_id,mes,muestras,muestras_fuera_tension,muestras_sin_servicio,muestras_manipulacion")) {
            calidad.forEach((clave, v) -> fila(out, clave, v[0], v[1], v[2], v[3]));
        }

        var eventos = new TreeMap<String, Long>();
        resumen.porMedidorMes.values().forEach(e -> e.eventos.forEach((k, v) -> eventos.merge(k, v, Long::sum)));
        var clasificaciones = new TreeMap<String, Long>();
        resultado.transformerBalances().forEach(b -> clasificaciones.merge(b.classification().name(), 1L, Long::sum));
        var criticos = resultado.transformerBalances().stream()
                .filter(b -> b.classification() == EnergyClassification.CRITICAL)
                .map(b -> b.transformerId().value()).distinct().sorted().toList();
        var circuitosCriticos = resultado.circuitBalances().stream()
                .filter(b -> b.classification() == EnergyClassification.CRITICAL)
                .map(b -> b.circuitId().value()).distinct().sorted().toList();

        var salida = new LinkedHashMap<String, Object>();
        salida.put("anio", resumen.anio);
        salida.put("filas", resumen.filas);
        salida.put("filasInvalidas", resumen.filasInvalidas);
        salida.put("filasOtroAnio", resumen.filasOtroAnio);
        salida.put("bytes", resumen.bytes);
        salida.put("resumenesMedidorMes", resumen.porMedidorMes.size());
        salida.put("dispositivosFueraDeTopologia", resumen.porMedidorMes.values().stream()
                .map(e -> e.medidor).filter(m -> !dispositivos.containsKey(m)).distinct().toList());
        salida.put("eventosPorCodigo", eventos);
        salida.put("clasificaciones", clasificaciones);
        salida.put("transformadoresCriticos", criticos);
        salida.put("circuitosCriticos", circuitosCriticos);
        if (referencia != null && Files.isReadable(referencia))
            salida.put("comparacionReferencia",
                    ComparadorReferencia.comparar(referencia, resultado, politicaUmbral(ejecucion)));
        salida.put("huellaResultado", huella(carpeta.resolve("balance_transformadores.csv"),
                carpeta.resolve("balance_circuitos.csv")));
        salida.put("ejecucion", ejecucion);
        Files.writeString(carpeta.resolve("resumen.json"),
                Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(salida), StandardCharsets.UTF_8);
        return salida;
    }

    private static BigDecimal politicaUmbral(Map<String, Object> ejecucion) {
        return new BigDecimal(String.valueOf(ejecucion.getOrDefault("umbralPct", "10")));
    }

    /** SHA-256 de los balances: si monolito y distribuida dan lo mismo, la huella coincide. */
    private static String huella(Path... archivos) throws IOException {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            for (Path p : archivos) digest.update(Files.readAllBytes(p));
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static PrintWriter csv(Path ruta, String encabezado) throws IOException {
        var out = new PrintWriter(Files.newBufferedWriter(ruta, StandardCharsets.UTF_8));
        out.print(encabezado + "\n");
        return out;
    }

    private static void fila(PrintWriter out, Object... valores) {
        var linea = new StringJoiner(",");
        for (Object v : valores)
            linea.add(v == null ? "" : v instanceof BigDecimal d ? d.toPlainString() : v.toString());
        out.print(linea + "\n");
    }

    private static String banderas(Set<QualityFlag> flags) {
        return String.join("|", flags.stream().map(Enum::name).sorted().toList());
    }

    private static String redondear(double v) { return String.format(Locale.ROOT, "%.4f", v); }
}
