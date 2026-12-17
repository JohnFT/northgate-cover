package com.northgate.insurance.identity.internal.domain.valueobjects;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record SessionPolicy(

        Duration refreshTokenTtl,

        Duration absoluteSessionTtl

) {

    public SessionPolicy {

        Objects.requireNonNull(refreshTokenTtl);
        Objects.requireNonNull(absoluteSessionTtl);

        if (refreshTokenTtl.isZero()
                || refreshTokenTtl.isNegative()) {

            throw new IllegalArgumentException(
                    "Refresh token TTL must be positive");
        }

        if (absoluteSessionTtl.isZero()
                || absoluteSessionTtl.isNegative()) {

            throw new IllegalArgumentException(
                    "Absolute session TTL must be positive");
        }

        if (refreshTokenTtl.compareTo(absoluteSessionTtl) > 0) {

            throw new IllegalArgumentException(
                    "Refresh token TTL cannot exceed session TTL");
        }
    }

    public Instant calculateSessionExpiration(Instant now) {

        Objects.requireNonNull(now);

        return now.plus(absoluteSessionTtl);
    }

    public Instant calculateRefreshTokenExpiration(
            Instant now,
            Instant sessionExpiresAt) {

        Objects.requireNonNull(now);
        Objects.requireNonNull(sessionExpiresAt);

        if (!now.isBefore(sessionExpiresAt)) {

            throw new IllegalArgumentException(
                    "Session has expired");
        }

        var refreshTokenExpiresAt = now.plus(refreshTokenTtl);

        return refreshTokenExpiresAt.isAfter(sessionExpiresAt)
                ? sessionExpiresAt
                : refreshTokenExpiresAt;
    }
}