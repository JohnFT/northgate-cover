package com.northgate.simple.defaults.beans.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CancellationResponse(UUID id, LocalDate effectiveDate, String status, String reason,
        Instant requestedAt, Instant withdrawnAt, String withdrawalReason) {
}
