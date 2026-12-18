package com.northgate.insurance.identity.api.models;

import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.user.api.models.UserId;

public record AuthenticationResult(
        boolean authenticated,
        UserId userId,
        Set<Role> roles,
        Set<Permission> permissions) {

    public AuthenticationResult {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);

        if (authenticated) {
            Objects.requireNonNull(userId);
        } else if (userId != null
                || !roles.isEmpty()
                || !permissions.isEmpty()) {
            throw new IllegalArgumentException(
                    "Invalid authentication failure result");
        }
    }

    public static AuthenticationResult success(
            UserId userId,
            Set<Role> roles,
            Set<Permission> permissions) {
        return new AuthenticationResult(
                true,
                userId,
                roles,
                permissions);
    }

    public static AuthenticationResult failure() {
        return new AuthenticationResult(
                false,
                null,
                Set.of(),
                Set.of());
    }
}