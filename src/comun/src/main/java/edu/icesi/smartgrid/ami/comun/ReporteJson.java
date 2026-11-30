package edu.icesi.smartgrid.ami.comun;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.UUID;

/** Convierte el JSON que envia la aplicacion de campo en un reporte validado. */
public final class ReporteJson {
    private ReporteJson() { }

    public static RepositorioAmi.Reporte leer(JsonNode cuerpo, String tecnicoId) {
        String id = cuerpo.path("idMensaje").asText("");
        if (id.isBlank()) id = "rep-" + UUID.randomUUID();
        String fecha = cuerpo.path("fechaHora").asText("");
        String observacion = cuerpo.path("observacion").asText("");
        if (observacion.length() > 500) throw new IllegalArgumentException("La observacion es demasiado larga");
        return new RepositorioAmi.Reporte(DecodificadorR12.identificador(id, "idMensaje"),
                DecodificadorR12.identificador(tecnicoId, "tecnicoId"),
                DecodificadorR12.identificador(cuerpo.path("transformadorId").asText(), "transformadorId"),
                cuerpo.path("medidorId").asText("").trim(),
                DecodificadorR12.identificador(cuerpo.path("tipoEvento").asText(), "tipoEvento"),
                fecha.isBlank() ? LocalDateTime.now().withNano(0) : DecodificadorR12.fecha(fecha),
                observacion);
    }
}
