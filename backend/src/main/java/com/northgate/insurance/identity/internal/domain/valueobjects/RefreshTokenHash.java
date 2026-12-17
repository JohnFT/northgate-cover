package com.northgate.insurance.identity.internal.domain.valueobjects;

import java.util.Objects;

public record RefreshTokenHash(String value) {

    public RefreshTokenHash {

        Objects.requireNonNull(value);

        if (!value.matches("[a-f0-9]{64}")) {

            throw new IllegalArgumentException(
                    "Invalid refresh token hash format");
        }
    }

    @Override
    public String toString() {
        return "RefreshTokenHash[value=[PROTECTED]]";
    }
}