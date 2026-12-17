package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** {@code policy.cancellation.scheduled}, schema version 1. */
public record CancellationScheduledPayload(
        UUID policyId,
        UUID cancellationId,
        LocalDate effectiveDate,
        Instant requestedAt,
        UUID requestedBy,
        String reason) {

    public CancellationScheduledPayload {
        required(policyId, "policyId");
        required(cancellationId, "cancellationId");
        required(effectiveDate, "effectiveDate");
        required(requestedAt, "requestedAt");
        required(requestedBy, "requestedBy");
        requiredText(reason, "reason");
    }
}
