package com.northgate.insurance.identity.internal.application.models;

import java.time.Instant;
import java.util.Objects;

public record AccessToken(

        String value,

        Instant issuedAt,

        Instant expiresAt

) {

    public AccessToken {

        Objects.requireNonNull(value);
        Objects.requireNonNull(issuedAt);
        Objects.requireNonNull(expiresAt);

        if (value.isBlank()) {
            throw new IllegalArgumentException(
                    "Access token cannot be blank");
        }

        if (!expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException(
                    "Access token expiration must be after issuance");
        }
    }

    public long expiresIn() {
        return expiresAt.getEpochSecond()
                - issuedAt.getEpochSecond();
    }

    @Override
    public String toString() {
        return "AccessToken[value=[PROTECTED], issuedAt="
                + issuedAt
                + ", expiresAt="
                + expiresAt
                + "]";
    }
}