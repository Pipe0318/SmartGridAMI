package edu.icesi.smartgrid.ami.monolith;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Objects;
final class Validation {
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
    static String id(String value, String field) {
        if (value == null || value.isBlank() || !value.equals(value.strip()) || value.codePointCount(0,value.length()) > 128 || value.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("identificador invalido: " + field);
        return value;
    }
    static LocalDateTime time(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}")) throw new IllegalArgumentException("timestamp invalido");
        try { var parsed = LocalDateTime.parse(value, TIME); if (parsed.getYear()<1) throw new IllegalArgumentException("año invalido"); return parsed; }
        catch (java.time.DateTimeException e) { throw new IllegalArgumentException("fecha invalida", e); }
    }
    static LocalDateTime time(LocalDateTime value) {
        if (value == null || value.getNano()!=0 || value.getYear()<1 || value.getYear()>9999) throw new IllegalArgumentException("timestamp fuera de formato");
        return value;
    }
    static double number(double value, boolean nonNegative, String field) {
        if (!Double.isFinite(value) || (nonNegative && value<0)) throw new IllegalArgumentException("valor invalido: " + field);
        return value == 0 ? 0 : value;
    }
    static <T> T required(T value, String field) { if (value == null) throw new IllegalArgumentException("falta " + field); return value; }
}
