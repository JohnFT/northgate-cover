package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

public record RefreshTokenResponse(

        String accessToken,

        String tokenType,

        long expiresIn,

        Instant expiresAt,

        Instant sessionExpiresAt,

        @Schema(description = "Same as in the login response: the password must be changed first.")
        boolean passwordChangeRequired

) {

    @Override
    public String toString() {

        return "RefreshTokenResponse[PROTECTED]";
    }
}