package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Cancellation effect of one policy version. */
public sealed interface CancellationChange {

    UUID cancellationId();

    /** A new outstanding cancellation. Requires none to be outstanding. */
    record Scheduled(
            UUID cancellationId,
            LocalDate effectiveDate,
            Instant requestedAt,
            UUID requestedBy,
            String reason) implements CancellationChange {

        public Scheduled {
            Objects.requireNonNull(cancellationId, "Cancellation ID is required");
            Objects.requireNonNull(effectiveDate, "Effective date is required");
            Objects.requireNonNull(requestedAt, "Request time is required");
            Objects.requireNonNull(requestedBy, "Requester is required");
            Objects.requireNonNull(reason, "Reason is required");
        }
    }

    /** Withdrawal of the outstanding cancellation with this id. */
    record Withdrawn(
            UUID cancellationId,
            Instant withdrawnAt,
            UUID withdrawnBy,
            String withdrawalReason) implements CancellationChange {

        public Withdrawn {
            Objects.requireNonNull(cancellationId, "Cancellation ID is required");
            Objects.requireNonNull(withdrawnAt, "Withdrawal time is required");
            Objects.requireNonNull(withdrawnBy, "Withdrawer is required");
            Objects.requireNonNull(withdrawalReason, "Withdrawal reason is required");
        }
    }
}
