package com.northgate.simple.identity.base.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CreateUserResponse(UUID userId, String username, String email, List<String> roles,
        Instant initialPasswordExpiresAt) {
}
