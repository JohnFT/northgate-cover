package com.northgate.simple.identity.base.dto.response;

import java.time.Instant;
import java.util.UUID;

/** The refresh token goes in the northgate_refresh cookie, not here. */
public record LoginResponse(String accessToken, String tokenType, long expiresIn, Instant expiresAt,
        Instant sessionExpiresAt, UUID userId, boolean passwordChangeRequired) {
}
