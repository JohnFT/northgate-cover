package com.northgate.insurance.identity.internal.application.commands.unlockcredentials;

import java.util.Objects;

import com.northgate.insurance.user.api.models.UserId;

public record UnlockCredentialsCommand(
        UserId agentId,
        UserId performedBy,
        String reason) {

    public UnlockCredentialsCommand {
        Objects.requireNonNull(agentId, "UserId ID is required");
        Objects.requireNonNull(performedBy, "Actor is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }

        reason = reason.strip();
    }
}