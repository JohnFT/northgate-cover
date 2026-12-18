package com.northgate.simple.bean.response;

import java.time.Instant;

public record LoginResponse(String token, Instant expiresAt, UserResponse user) {
}
