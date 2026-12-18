package com.northgate.insurance.identity.internal.application.commands.revokerole;

import java.util.Objects;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.user.api.models.UserId;

public record RevokeRoleCommand(
        UserId userId,
        Role role,
        UserId performedBy,
        String reason) {
    public RevokeRoleCommand {
        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(role, "Role is required");
        Objects.requireNonNull(performedBy, "Actor is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }

        reason = reason.strip();
    }
}