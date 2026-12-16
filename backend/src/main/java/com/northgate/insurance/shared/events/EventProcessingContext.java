package com.northgate.insurance.shared.events;

import java.util.Objects;
import java.util.UUID;

public record EventProcessingContext(
        UUID correlationId,
        UUID causationId) {

    public EventProcessingContext {
        Objects.requireNonNull(
                correlationId,
                "Correlation ID is required");

        Objects.requireNonNull(
                causationId,
                "Causation ID is required");
    }
}