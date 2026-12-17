package com.northgate.insurance.policy.internal.domain.valuobjects;

import java.util.Objects;
import java.util.UUID;

public record CancellationId(UUID value) {
    public CancellationId {
        Objects.requireNonNull(value);
    }

    public static CancellationId generate() {
        return new CancellationId(UUID.randomUUID());
    }

    public static CancellationId of(String value) {
        return new CancellationId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();

    }
}
