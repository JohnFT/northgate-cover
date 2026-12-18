package com.northgate.insurance.projection.internal.application.models.policy;

import java.util.List;
import java.util.Objects;

/**
 * Everything aggregate version 1 of a policy adds to the read model. It is
 * written as one unit.
 */
public record IssuedPolicyProjection(
        PolicySummary summary,
        PolicyDetails details,
        PolicyVersionRecord initialVersion,
        List<PremiumMovementRecord> movements) {

    public IssuedPolicyProjection {
        Objects.requireNonNull(summary, "Summary is required");
        Objects.requireNonNull(details, "Details are required");
        Objects.requireNonNull(initialVersion, "Initial version is required");
        movements = List.copyOf(movements);

        if (summary.stamp().aggregateVersion() != 1 || initialVersion.versionNumber() != 1) {
            throw new IllegalArgumentException("An issued policy is aggregate version 1");
        }

        if (details.latestCancellation() != null) {
            throw new IllegalArgumentException("An issued policy has no cancellation");
        }
    }
}
