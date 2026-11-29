package edu.icesi.smartgrid.ami.distributed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class Json {
    public static final ObjectMapper MAPPER = com.fasterxml.jackson.databind.json.JsonMapper.builder()
            .enable(com.fasterxml.jackson.databind.MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .findAndAddModules().build();
    private Json() { }
    public static String write(Object value) {
        try { return MAPPER.writeValueAsString(value); }
        catch (java.io.IOException e) { throw new IllegalArgumentException("JSON invalido", e); }
    }
    public static JsonNode read(String value) {
        try { return MAPPER.readTree(value); }
        catch (java.io.IOException e) { throw new IllegalArgumentException("JSON invalido", e); }
    }
    public static String text(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || !value.isTextual() || value.asText().isBlank() || value.asText().length() > 256)
            throw new IllegalArgumentException("Campo invalido: " + key);
        return value.asText();
    }
}
