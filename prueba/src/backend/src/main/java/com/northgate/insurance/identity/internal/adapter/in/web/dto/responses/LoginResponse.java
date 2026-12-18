package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(

        UUID userId,

        String accessToken,

        String tokenType,

        long expiresIn,

        Instant expiresAt,

        Instant sessionExpiresAt,

        @Schema(description = "True when the user signed in with a temporary password: every endpoint except GET /api/auth/me, POST /api/auth/change-password, /refresh and /logout answers 403 PASSWORD_CHANGE_REQUIRED until the password is changed.")
        boolean passwordChangeRequired

) {

    @Override
    public String toString() {

        return "LoginResponse[PROTECTED]";
    }
}