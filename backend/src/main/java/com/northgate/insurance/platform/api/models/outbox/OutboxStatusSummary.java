package com.northgate.insurance.platform.api.models.outbox;

import java.time.Instant;

/** Outbox counts by publication status. */
public record OutboxStatusSummary(
        long pending,
        long processing,
        long published,
        long failed,
        Instant oldestUnpublishedOccurredAt,
        boolean publisherEnabled) {
}
