package com.northgate.insurance.identity.internal.application.commands.deactivateuser;

import java.util.Objects;

import com.northgate.insurance.user.api.models.UserId;

public record DeactivateUserCommand(
        UserId userId,
        UserId performedBy,
        String reason) {

    public DeactivateUserCommand {
        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(performedBy, "Actor is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }

        reason = reason.strip();
    }
}
