package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** {@code policy.endorsement.withdrawn}, schema version 1. */
public record EndorsementWithdrawnPayload(
        UUID policyId,
        long versionNumber,
        LocalDate effectiveDate,
        Instant withdrawnAt,
        UUID withdrawnBy,
        String withdrawalReason) {

    public EndorsementWithdrawnPayload {
        required(policyId, "policyId");
        required(versionNumber, "versionNumber");
        required(effectiveDate, "effectiveDate");
        required(withdrawnAt, "withdrawnAt");
        required(withdrawnBy, "withdrawnBy");
        requiredText(withdrawalReason, "withdrawalReason");
    }
}
