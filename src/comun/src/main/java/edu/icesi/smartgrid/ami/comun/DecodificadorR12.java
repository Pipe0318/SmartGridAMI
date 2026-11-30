package edu.icesi.smartgrid.ami.comun;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** Extrae y valida los campos R12 de una trama separada por comas. Sin estado, se puede compartir. */
public final class DecodificadorR12 {
    public static final DateTimeFormatter FORMATO =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    private DecodificadorR12() { }

    public static LecturaR12 decodificar(String trama) {
        if (trama == null || trama.length() > 512) throw new IllegalArgumentException("Trama vacia o demasiado larga");
        String[] campos = trama.split(",", -1);
        if (campos.length != 7) throw new IllegalArgumentException("La trama R12 tiene 7 campos, llegaron " + campos.length);
        double voltaje = numero(campos[3], "voltaje_rms");
        double potencia = numero(campos[4], "potencia_activa");
        double energia = numero(campos[5], "energia_acumulada");
        if (voltaje < 0 || energia < 0) throw new IllegalArgumentException("Voltaje y energia no pueden ser negativos");
        return new LecturaR12(identificador(campos[0], "meter_id"), identificador(campos[1], "transformer_id"),
                fecha(campos[2]), voltaje, potencia, energia, identificador(campos[6], "event_code"));
    }

    public static LocalDateTime fecha(String texto) {
        try { return LocalDateTime.parse(texto.trim(), FORMATO); }
        catch (DateTimeParseException | NullPointerException e) {
            throw new IllegalArgumentException("Fecha invalida, se espera YYYY-MM-DD HH:MM:SS");
        }
    }

    public static String identificador(String valor, String campo) {
        if (valor == null || valor.isBlank() || valor.length() > 64 || valor.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Campo invalido: " + campo);
        return valor.trim();
    }

    private static double numero(String texto, String campo) {
        try {
            double valor = Double.parseDouble(texto.trim());
            if (!Double.isFinite(valor)) throw new IllegalArgumentException("Campo no finito: " + campo);
            return valor;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Campo numerico invalido: " + campo);
        }
    }
}
