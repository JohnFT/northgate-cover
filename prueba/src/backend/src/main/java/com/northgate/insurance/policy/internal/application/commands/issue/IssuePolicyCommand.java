package com.northgate.insurance.policy.internal.application.commands.issue;

import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.user.api.models.UserId;

public record IssuePolicyCommand(

        UUID quoteId,

        UserId performedBy,

        String reason

) {

    public IssuePolicyCommand {

        Objects.requireNonNull(
                quoteId,
                "Quote ID is required");

        Objects.requireNonNull(
                performedBy,
                "Performed by is required");

        Objects.requireNonNull(
                reason,
                "Reason is required");

        if (reason.isBlank()) {

            throw new IllegalArgumentException(
                    "Reason cannot be blank");
        }

        reason = reason.strip();
    }
}