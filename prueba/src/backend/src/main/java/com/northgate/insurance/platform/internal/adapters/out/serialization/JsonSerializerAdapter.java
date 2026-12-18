package com.northgate.insurance.platform.internal.adapters.out.serialization;

import java.util.Objects;

import com.northgate.insurance.shared.messaging.JsonSerializerInterface;

import tools.jackson.databind.ObjectMapper;

public class JsonSerializerAdapter implements JsonSerializerInterface {
    private final ObjectMapper objectMapper;

    public JsonSerializerAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String serialize(Object value) {
        Objects.requireNonNull(value, "Value is required");
        return objectMapper.writeValueAsString(value);
    }

}
