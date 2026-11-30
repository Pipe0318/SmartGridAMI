package edu.icesi.smartgrid.ami.comun;

import java.time.LocalDateTime;

/** Los siete campos del requerimiento R12. */
public record LecturaR12(String medidorId, String transformadorId, LocalDateTime fechaHora,
                         double voltajeRms, double potenciaActivaKw, double energiaAcumuladaKwh,
                         String codigoEvento) {

    /** Reconstruye la trama tal como viaja en el datagrama (mismo formato del dataset). */
    public String comoTrama() {
        return medidorId + ',' + transformadorId + ',' + DecodificadorR12.FORMATO.format(fechaHora) + ','
                + voltajeRms + ',' + potenciaActivaKw + ',' + energiaAcumuladaKwh + ',' + codigoEvento;
    }
}
