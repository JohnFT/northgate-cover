package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.northgate.insurance.identity.api.models.Role;

import io.swagger.v3.oas.annotations.media.Schema;

public record CreateUserResponse(
        UUID userId,
        String username,
        String email,
        Set<Role> roles,
        @Schema(description = "Until when the identification number signs the user in.")
        Instant initialPasswordExpiresAt) {
}
