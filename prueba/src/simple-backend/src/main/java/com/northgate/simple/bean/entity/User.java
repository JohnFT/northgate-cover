package com.northgate.simple.bean.entity;

import java.time.Instant;
import java.util.UUID;

public record User(UUID id, String username, String email, String firstName, String lastName,
        String passwordHash, String roles, boolean active, boolean mustChangePassword, Instant createdAt) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}
