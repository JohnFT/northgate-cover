package com.northgate.insurance.agent.api.models;

import java.util.Objects;
import java.util.UUID;

public record AgentId(UUID value) {
    public AgentId {
        Objects.requireNonNull(value, "Agent Id is required");
    }

    public static AgentId generate() {
        return new AgentId(UUID.randomUUID());
    }

    public static AgentId of(String value) {
        return new AgentId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
