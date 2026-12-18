package com.northgate.insurance.identity.internal.application.commands.activateuser;

import java.util.Objects;

import com.northgate.insurance.user.api.models.UserId;

public record ActivateUserCommand(
        UserId userId,
        UserId performedBy,
        String reason) {

    public ActivateUserCommand {
        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(performedBy, "Actor is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }

        reason = reason.strip();
    }
}
