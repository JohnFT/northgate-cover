package com.northgate.simple.bean.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Cancellation(UUID id, UUID policyId, LocalDate effectiveDate, String reason, Instant requestedAt,
        UUID requestedBy, Instant withdrawnAt, UUID withdrawnBy, String withdrawalReason) {

    public boolean withdrawn() {
        return withdrawnAt != null;
    }
}
