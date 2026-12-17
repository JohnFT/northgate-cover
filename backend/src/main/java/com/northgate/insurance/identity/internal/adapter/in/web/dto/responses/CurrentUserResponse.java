package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.util.List;
import java.util.UUID;

public record CurrentUserResponse(

        UUID userId,

        String username,

        String firstName,

        String lastName,

        String fullName,

        List<String> roles,

        List<String> permissions

) {

    public CurrentUserResponse {

        roles = List.copyOf(roles);

        permissions = List.copyOf(permissions);
    }
}