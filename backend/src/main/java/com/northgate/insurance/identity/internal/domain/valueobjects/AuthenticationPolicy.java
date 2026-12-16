package com.northgate.insurance.identity.internal.domain.valueobjects;

import java.time.Duration;
import java.util.Objects;

public record AuthenticationPolicy(
        int maxFailedAttempts,
        Duration lockDuration) {

    public AuthenticationPolicy {
        Objects.requireNonNull(
                lockDuration,
                "Lock duration is required");

        if (maxFailedAttempts <= 0) {
            throw new IllegalArgumentException(
                    "Maximum failed attempts must be positive");
        }

        if (lockDuration.isNegative() || lockDuration.isZero()) {
            throw new IllegalArgumentException(
                    "Lock duration must be positive");
        }
    }
}