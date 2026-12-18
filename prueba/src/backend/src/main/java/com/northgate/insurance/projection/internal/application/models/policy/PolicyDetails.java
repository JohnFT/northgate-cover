package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Stored per-policy attributes that listings do not need
 * ({@code policy_details}).
 */
public record PolicyDetails(
        UUID policyId,
        String marketId,
        int marketVersion,
        UUID issuedBy,
        String issueReason,
        PolicyCancellation latestCancellation,
        long aggregateVersion,
        Instant projectedAt) {

    public PolicyDetails {
        Objects.requireNonNull(policyId, "Policy ID is required");
        Objects.requireNonNull(marketId, "Market ID is required");
        Objects.requireNonNull(issuedBy, "Issuer is required");
        Objects.requireNonNull(issueReason, "Issue reason is required");
        Objects.requireNonNull(projectedAt, "Projection time is required");
    }

    public Optional<PolicyCancellation> cancellation() {
        return Optional.ofNullable(latestCancellation);
    }
}
