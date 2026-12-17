package com.northgate.insurance.projection.internal.application.services;

import java.time.Instant;
import java.util.Objects;

import com.northgate.insurance.projection.internal.application.models.quote.QuoteStatus;

/**
 * Mirrors {@code Quote.getStatus(now)}: ISSUED is final; otherwise the quote
 * is EXPIRED from its expiration instant on (inclusive), else OPEN. No
 * scheduled job updates stored statuses.
 */
public final class QuoteStatusEvaluator {

    public QuoteStatus status(QuoteStatus storedLifecycle, Instant expiresAt, Instant now) {

        Objects.requireNonNull(storedLifecycle, "Lifecycle status is required");
        Objects.requireNonNull(expiresAt, "Expiration time is required");
        Objects.requireNonNull(now, "Evaluation time is required");

        if (storedLifecycle == QuoteStatus.ISSUED) {
            return QuoteStatus.ISSUED;
        }

        return now.isBefore(expiresAt) ? QuoteStatus.OPEN : QuoteStatus.EXPIRED;
    }
}
