package com.northgate.simple.defaults.beans.response;

import java.time.Instant;

public record LoginResponse(String token, Instant expiresAt, UserResponse user) {
}
