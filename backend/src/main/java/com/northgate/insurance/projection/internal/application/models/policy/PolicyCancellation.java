package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Latest cancellation request of a policy as stored ({@code policy_details}).
 * Withdrawal fields are null unless {@code storedStatus} is WITHDRAWN.
 */
public record PolicyCancellation(
        UUID cancellationId,
        PolicyCancellationStatus storedStatus,
        LocalDate effectiveDate,
        Instant requestedAt,
        UUID requestedBy,
        String reason,
        Instant withdrawnAt,
        UUID withdrawnBy,
        String withdrawalReason) {

    public PolicyCancellation {
        Objects.requireNonNull(cancellationId, "Cancellation ID is required");
        Objects.requireNonNull(storedStatus, "Cancellation status is required");
        Objects.requireNonNull(effectiveDate, "Effective date is required");
        Objects.requireNonNull(requestedAt, "Request time is required");
        Objects.requireNonNull(requestedBy, "Requester is required");
        Objects.requireNonNull(reason, "Reason is required");

        if (!storedStatus.isStorable()) {
            throw new IllegalArgumentException("EFFECTIVE is derived, never stored");
        }

        boolean withdrawn = storedStatus == PolicyCancellationStatus.WITHDRAWN;

        if (withdrawn != (withdrawnAt != null)
                || withdrawn != (withdrawnBy != null)
                || withdrawn != (withdrawalReason != null)) {
            throw new IllegalArgumentException("Withdrawal information is inconsistent");
        }
    }
}
