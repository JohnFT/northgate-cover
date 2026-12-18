package com.northgate.simple.identity.base.dto.response;

import java.util.List;
import java.util.UUID;

public record UserResponse(UUID id, String username, String email, String fullName, List<String> roles,
        boolean active, boolean mustChangePassword) {
}
