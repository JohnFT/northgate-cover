package com.northgate.insurance.identity.internal.application.models;

import java.util.Objects;

public record RefreshToken(String value) {

    public RefreshToken {

        Objects.requireNonNull(value);

        if (!value.matches("[A-Za-z0-9_-]{43,86}")) {

            throw new IllegalArgumentException(
                    "Invalid refresh token format");
        }
    }

    @Override
    public String toString() {
        return "RefreshToken[value=[PROTECTED]]";
    }
}