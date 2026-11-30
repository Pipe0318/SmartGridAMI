package edu.icesi.smartgrid.ami.distribuida.apiexterna;

import com.fasterxml.jackson.databind.JsonNode;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.contratos.IConsultaDatosConsumoPrx;
import edu.icesi.smartgrid.ami.contratos.IConsultaHistoricaPrx;
import java.util.*;

/** C13. Gestor de indicadores e historicos: convierte los datos de C4 en indicadores publicables. */
public final class C13GestorIndicadoresHistoricos implements IConsultaIndicadoresExternos {
    private static final double HORAS_POR_MUESTRA = 30.0 / 3600.0;

    private final IConsultaDatosConsumoPrx consumo;      // C4
    private final IConsultaHistoricaPrx historico;       // C4

    public C13GestorIndicadoresHistoricos(IConsultaDatosConsumoPrx consumo, IConsultaHistoricaPrx historico) {
        this.consumo = consumo;
        this.historico = historico;
    }

    @Override
    public List<Map<String, Object>> indicadores(String zona, String mes) throws Exception {
        var salida = new ArrayList<Map<String, Object>>();
        for (JsonNode fila : Json.leer(consumo.datosCalidad(zona))) {
            if (!mes.isEmpty() && !fila.path("mes").asText().equals(mes)) continue;
            long muestras = fila.path("muestras").asLong();
            if (muestras == 0) continue;
            // dispositivos equivalentes: cuantos medidores completos suman esas muestras en un mes de 30 dias
            double dispositivos = muestras / (30 * 24 / HORAS_POR_MUESTRA);
            double horasSinServicio = fila.path("sin_servicio").asLong() * HORAS_POR_MUESTRA;
            var i = new LinkedHashMap<String, Object>();
            i.put("zona", fila.path("zona").asText());
            i.put("mes", fila.path("mes").asText());
            i.put("calidadTensionPct", redondear(100.0 * (muestras - fila.path("fuera_tension").asLong()) / muestras));
            i.put("continuidadServicioPct", redondear(100.0 * (muestras - fila.path("sin_servicio").asLong()) / muestras));
            i.put("horasSinServicioPorDispositivo", redondear(horasSinServicio / Math.max(1, dispositivos)));
            i.put("lecturasConManipulacion", fila.path("manipulacion").asLong());
            i.put("reportesDeCampo", fila.path("reportes_campo").asLong());
            i.put("lecturasEvaluadas", muestras);
            salida.add(i);
        }
        return salida;
    }

    @Override
    public Map<String, Object> historialConsumo(String medidorId) throws Exception {
        var respuesta = new LinkedHashMap<String, Object>();
        respuesta.put("medidorId", medidorId);
        respuesta.put("consumoMensual", Json.leer(consumo.consumoMensual(medidorId)));
        respuesta.put("lecturasRecientes", Json.leer(historico.lecturasRecientes(medidorId, 20)));
        return respuesta;
    }

    private static double redondear(double v) { return Math.round(v * 1000) / 1000.0; }
}
