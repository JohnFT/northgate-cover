package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.time.Instant;
import java.util.UUID;

public record LoginResponse(

        UUID userId,

        String accessToken,

        String tokenType,

        long expiresIn,

        Instant expiresAt,

        Instant sessionExpiresAt

) {

    @Override
    public String toString() {

        return "LoginResponse[PROTECTED]";
    }
}