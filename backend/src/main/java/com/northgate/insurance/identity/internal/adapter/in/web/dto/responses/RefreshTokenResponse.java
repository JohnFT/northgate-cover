package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.time.Instant;

public record RefreshTokenResponse(

        String accessToken,

        String tokenType,

        long expiresIn,

        Instant expiresAt,

        Instant sessionExpiresAt

) {

    @Override
    public String toString() {

        return "RefreshTokenResponse[PROTECTED]";
    }
}