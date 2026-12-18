package com.northgate.simple.identity.base.dto.response;

import java.time.Instant;

public record RefreshTokenResponse(String accessToken, String tokenType, long expiresIn, Instant expiresAt,
        Instant sessionExpiresAt, boolean passwordChangeRequired) {
}
