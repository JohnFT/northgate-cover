package com.northgate.simple.identity.base.mapper;

import com.northgate.simple.identity.base.dto.request.CreateUserRequest;
import com.northgate.simple.identity.common.entity.User;

import java.time.Instant;
import java.util.UUID;

/** Request → User entity. */
public final class UserMapper {

    private UserMapper() {
    }

    public static User toEntity(CreateUserRequest request, Instant now) {
        String email = request.email() == null || request.email().isBlank() ? null
                : request.email().strip().toLowerCase();
        return new User(UUID.randomUUID(), request.username().strip(), email, request.firstName().strip(),
                request.lastName().strip(), request.idType().name(), request.idNumber().strip(), now);
    }
}
