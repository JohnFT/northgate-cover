package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

public record CurrentUserResponse(

        UUID userId,

        String username,

        @Schema(nullable = true, description = "Normalized (lower-case) email address; users created before emails existed have none.")
        String email,

        String firstName,

        String lastName,

        String fullName,

        List<String> roles,

        List<String> permissions,

        @Schema(description = "The user signed in with a temporary password and must change it before using anything else.")
        boolean passwordChangeRequired

) {

    public CurrentUserResponse {

        roles = List.copyOf(roles);

        permissions = List.copyOf(permissions);
    }
}