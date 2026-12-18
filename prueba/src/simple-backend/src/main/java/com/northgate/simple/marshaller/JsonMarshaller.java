package com.northgate.simple.marshaller;

import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/** Object ↔ JSON text, in one place (error bodies today, event payloads for the sync). */
@Component
public class JsonMarshaller {

    private final JsonMapper mapper;

    public JsonMarshaller(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public String write(Object value) {
        return mapper.writeValueAsString(value);
    }

    public <T> T read(String json, Class<T> type) {
        return mapper.readValue(json, type);
    }
}
