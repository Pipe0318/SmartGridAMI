package edu.icesi.smartgrid.ami.comun;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class Json {
    public static final ObjectMapper MAPPER = new ObjectMapper();
    private Json() { }

    public static String escribir(Object valor) {
        try { return MAPPER.writeValueAsString(valor); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    public static JsonNode leer(String texto) {
        try { return MAPPER.readTree(texto); }
        catch (JsonProcessingException e) { throw new IllegalArgumentException("JSON invalido", e); }
    }
}
