package com.northgate.insurance.quotation.api.models;

import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.user.api.models.UserId;

public record QuoteIssuanceRequest(UUID quoteId,
        UUID policyId,
        long expectedVersion,
        UserId performedBy,
        String reason) {

    public QuoteIssuanceRequest {

        Objects.requireNonNull(quoteId);
        Objects.requireNonNull(policyId);
        Objects.requireNonNull(performedBy);
        Objects.requireNonNull(reason);

        if (expectedVersion < 1) {
            throw new IllegalArgumentException(
                    "Expected version must be positive");
        }

        if (reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }

        reason = reason.strip();
    }

}
