package com.northgate.insurance.platform.api.models.outbox;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** Outbox counts by publication status. */
public record OutboxStatusSummary(
        long pending,
        long processing,
        long published,
        long failed,
        @Schema(nullable = true) Instant oldestUnpublishedOccurredAt,
        boolean publisherEnabled) {
}
