package com.northgate.insurance.projection.internal.application.models.policy;

import java.util.Currency;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.shared.Money;

/**
 * Everything one complete aggregate version after version 1 changes in the
 * read model. The repository applies it as one unit, and only when the
 * policy rows are exactly at the previous aggregate version.
 *
 * @param newVersion         nullable: endorsement
 * @param cancellationChange nullable: cancellation scheduled or withdrawn
 * @param netPremiumDelta    sum of {@code movements}
 */
public record PolicyVersionChange(
        UUID policyId,
        Currency currency,
        VersionStamp stamp,
        PolicyVersionRecord newVersion,
        CancellationChange cancellationChange,
        List<PremiumMovementRecord> movements,
        Money netPremiumDelta,
        com.northgate.insurance.projection.internal.application.models.payloads.EndorsementWithdrawnPayload withdrawal) {

    public PolicyVersionChange {
        Objects.requireNonNull(policyId, "Policy ID is required");
        Objects.requireNonNull(currency, "Currency is required");
        Objects.requireNonNull(stamp, "Version stamp is required");
        Objects.requireNonNull(netPremiumDelta, "Net premium delta is required");
        movements = List.copyOf(movements);

        if (stamp.aggregateVersion() < 2) {
            throw new IllegalArgumentException("Version changes start at aggregate version 2");
        }

        if (newVersion == null && cancellationChange == null && withdrawal == null) {
            throw new IllegalArgumentException("A version must change the policy");
        }

        if (!netPremiumDelta.currency().equals(currency)) {
            throw new IllegalArgumentException("Net premium delta currency mismatch");
        }
    }

    public Optional<PolicyVersionRecord> endorsement() {
        return Optional.ofNullable(newVersion);
    }

    public Optional<CancellationChange> cancellation() {
        return Optional.ofNullable(cancellationChange);
    }
}
