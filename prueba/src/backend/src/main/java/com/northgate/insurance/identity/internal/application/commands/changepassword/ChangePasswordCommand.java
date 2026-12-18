package com.northgate.insurance.identity.internal.application.commands.changepassword;

import java.util.Objects;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

public record ChangePasswordCommand(
        UserId userId,
        SessionId sessionId,
        String currentPassword,
        String newPassword) {

    public ChangePasswordCommand {
        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(sessionId, "Session ID is required");

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException(
                    "Current password is required");
        }

        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException(
                    "New password is required");
        }
    }

    @Override
    public String toString() {
        return "ChangePasswordCommand[PROTECTED]";
    }
}