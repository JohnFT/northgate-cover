package com.northgate.simple.policy.base.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** status: SCHEDULED, EFFECTIVE or WITHDRAWN on the requested date. */
public record PolicyCancellationResponse(UUID cancellationId, String status, LocalDate effectiveDate,
        Instant requestedAt, UUID requestedBy, String reason, Instant withdrawnAt, UUID withdrawnBy,
        String withdrawalReason) {
}
