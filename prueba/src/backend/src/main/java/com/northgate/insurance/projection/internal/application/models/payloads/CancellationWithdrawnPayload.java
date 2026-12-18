package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** {@code policy.cancellation.withdrawn}, schema version 1. */
public record CancellationWithdrawnPayload(
        UUID policyId,
        UUID cancellationId,
        LocalDate effectiveDate,
        Instant withdrawnAt,
        UUID withdrawnBy,
        String withdrawalReason) {

    public CancellationWithdrawnPayload {
        required(policyId, "policyId");
        required(cancellationId, "cancellationId");
        required(effectiveDate, "effectiveDate");
        required(withdrawnAt, "withdrawnAt");
        required(withdrawnBy, "withdrawnBy");
        requiredText(withdrawalReason, "withdrawalReason");
    }
}
