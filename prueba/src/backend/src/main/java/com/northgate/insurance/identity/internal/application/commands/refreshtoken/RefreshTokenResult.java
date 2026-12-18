package com.northgate.insurance.identity.internal.application.commands.refreshtoken;

import java.util.Objects;

import com.northgate.insurance.identity.internal.application.models.AuthenticationTokenResult;

public sealed interface RefreshTokenResult
        permits RefreshTokenResult.Success,
        RefreshTokenResult.InvalidToken,
        RefreshTokenResult.ReuseDetected {

    record Success(
            AuthenticationTokenResult tokens) implements RefreshTokenResult {

        public Success {
            Objects.requireNonNull(tokens);
        }

        @Override
        public String toString() {
            return "Success[PROTECTED]";
        }
    }

    record InvalidToken()
            implements RefreshTokenResult {
    }

    record ReuseDetected()
            implements RefreshTokenResult {
    }
}