package com.northgate.simple.identity.base.dto.response;

import java.time.Instant;

public record LoginResponse(String token, Instant expiresAt, UserResponse user) {
}
