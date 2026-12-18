package com.northgate.insurance.policy.internal.domain.valuobjects;

import java.util.Objects;
import java.util.UUID;

public record PolicyId(UUID value) {
    public PolicyId {
        Objects.requireNonNull(value);
    }

    public static PolicyId generate() {
        return new PolicyId(UUID.randomUUID());
    }

    public static PolicyId of(String value) {
        return new PolicyId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
