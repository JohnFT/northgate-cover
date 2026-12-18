package com.northgate.simple.defaults.mappers;

import java.time.Instant;
import java.util.UUID;

import com.northgate.simple.defaults.beans.request.CreateUserRequest;
import com.northgate.simple.defaults.models.entity.User;

/** Request → User entity. */
public final class UserMapper {

    private UserMapper() {
    }

    public static User toEntity(CreateUserRequest request, Instant now) {
        String email = request.email() == null || request.email().isBlank() ? null
                : request.email().strip().toLowerCase();
        return new User(UUID.randomUUID(), request.username().strip(), email, request.firstName().strip(),
                request.lastName().strip(), request.idType(), request.idNumber().strip(), now);
    }
}
