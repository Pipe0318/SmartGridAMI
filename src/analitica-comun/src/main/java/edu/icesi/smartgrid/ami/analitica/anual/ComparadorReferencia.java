package edu.icesi.smartgrid.ami.analitica.anual;

import edu.icesi.smartgrid.ami.analitica.r7.R7Result;
import edu.icesi.smartgrid.ami.analitica.r7.TransformerMonthlyBalance;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.*;

/** Contrasta lo calculado contra balance_mensual_referencia.csv que entrego el curso. */
public final class ComparadorReferencia {
    private ComparadorReferencia() { }

    public static Map<String, Object> comparar(Path referencia, R7Result resultado, BigDecimal umbralPct)
            throws IOException {
        var calculado = new HashMap<String, TransformerMonthlyBalance>();
        for (var b : resultado.transformerBalances())
            calculado.put(b.transformerId().value() + '|' + b.month().getMonthValue(), b);
        int filas = 0, comparadas = 0, coincidenClase = 0, altoRiesgoReferencia = 0, altoRiesgoDetectado = 0,
                falsosPositivos = 0;
        double maxMacro = 0, maxMedidores = 0, maxPct = 0, sumaPct = 0;
        var diferencias = new ArrayList<String>();
        for (var f : TopologiaRed.filas(referencia)) {
            filas++;
            String transformador = f.get("transformer_id");
            int mes = Integer.parseInt(f.get("mes"));
            var b = calculado.get(transformador + '|' + mes);
            if (b == null || b.lossPct() == null) {
                diferencias.add(transformador + " mes " + mes + ": sin balance calculado");
                continue;
            }
            comparadas++;
            maxMacro = Math.max(maxMacro, relativa(b.macroKwh(), f.get("energia_inyectada_kwh")));
            maxMedidores = Math.max(maxMedidores, relativa(b.smartKwh(), f.get("energia_registrada_medidores_kwh")));
            double dif = Math.abs(b.lossPct().doubleValue() - Double.parseDouble(f.get("porcentaje_perdidas")));
            maxPct = Math.max(maxPct, dif);
            sumaPct += dif;
            boolean riesgoRef = !f.get("clasificacion_analitica").startsWith("NORMAL");
            boolean riesgo = b.lossPct().compareTo(umbralPct) >= 0;
            if (riesgoRef) altoRiesgoReferencia++;
            if (riesgoRef && riesgo) altoRiesgoDetectado++;
            if (!riesgoRef && riesgo) falsosPositivos++;
            if (riesgoRef == riesgo) coincidenClase++;
            else diferencias.add(transformador + " mes " + mes + ": referencia "
                    + f.get("porcentaje_perdidas") + " %, calculado " + b.lossPct() + " %");
        }
        var salida = new LinkedHashMap<String, Object>();
        salida.put("filasReferencia", filas);
        salida.put("filasComparadas", comparadas);
        salida.put("coincidenciaClasificacion", coincidenClase);
        salida.put("altoRiesgoReferencia", altoRiesgoReferencia);
        salida.put("altoRiesgoDetectado", altoRiesgoDetectado);
        salida.put("falsosPositivos", falsosPositivos);
        salida.put("maxErrorRelativoMacroPct", maxMacro * 100);
        salida.put("maxErrorRelativoMedidoresPct", maxMedidores * 100);
        salida.put("maxDiferenciaPorcentajePerdidasPuntos", maxPct);
        salida.put("mediaDiferenciaPorcentajePerdidasPuntos", comparadas == 0 ? null : sumaPct / comparadas);
        salida.put("diferencias", diferencias.stream().limit(20).toList());
        return salida;
    }

    private static double relativa(BigDecimal calculado, String referencia) {
        double r = Double.parseDouble(referencia);
        return r == 0 ? 0 : Math.abs(calculado.doubleValue() - r) / r;
    }
}
