package com.northgate.insurance.shared.messaging;

import java.util.Objects;
import java.util.UUID;

public record EventContext(
        UUID correlationId,
        UUID causationId,
        int eventSequence) {
    public EventContext {
        Objects.requireNonNull(
                correlationId,
                "Correlation ID is required");

        Objects.requireNonNull(
                causationId,
                "Causation ID is required");

        if (eventSequence < 1) {
            throw new IllegalArgumentException(
                    "Event sequence must be positive");
        }
    }
}