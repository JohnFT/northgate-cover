package com.northgate.simple.defaults.messaging;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Object ↔ JSON. The only class that talks to Jackson; the other marshallers build on it. */
@Component
public class JsonSerializer {

    private final JsonMapper mapper;

    public JsonSerializer(JsonMapper mapper) {
        this.mapper = mapper;
    }

    /** Object → JSON text. */
    public String marshal(Object value) {
        return mapper.writeValueAsString(value);
    }

    /** JSON text → object. */
    public <T> T unmarshal(String json, Class<T> type) {
        return mapper.readValue(json, type);
    }

    /** Object → JSON tree (an event payload nested inside its envelope). */
    public JsonNode marshalTree(Object value) {
        return mapper.valueToTree(value);
    }
}
