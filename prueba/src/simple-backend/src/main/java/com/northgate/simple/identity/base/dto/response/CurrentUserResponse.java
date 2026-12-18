package com.northgate.simple.identity.base.dto.response;

import java.util.List;
import java.util.UUID;

public record CurrentUserResponse(UUID userId, String username, String email, String firstName, String lastName,
        String fullName, List<String> roles, List<String> permissions, boolean passwordChangeRequired) {
}
