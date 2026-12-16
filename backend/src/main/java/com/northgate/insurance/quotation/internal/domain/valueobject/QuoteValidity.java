package com.northgate.insurance.quotation.internal.domain.valueobject;

import java.time.Duration;
import java.time.Instant;

public record QuoteValidity(Instant createdAt, Instant expiredAt) {
    private static final Duration MAX_VALIDITY_PERIOD = Duration.ofDays(30);

    public QuoteValidity {
        if (createdAt == null || expiredAt == null) {
            throw new IllegalArgumentException("Validity dates are required");
        }

        if (!expiredAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("Expiration date must be after creation date");
        }

        if (expiredAt.isAfter(createdAt.plus(MAX_VALIDITY_PERIOD))) {
            throw new IllegalArgumentException(
                    "Quote validity cannot exceed 30 days");
        }
    }

    public static QuoteValidity create(Instant createdAt) {
        return create(createdAt, MAX_VALIDITY_PERIOD);
    }

    public static QuoteValidity create(Instant createdAt, Duration validityPeriod) {
        if (createdAt == null || validityPeriod == null) {
            throw new IllegalArgumentException("Creation date and validity period are required");
        }
        return new QuoteValidity(createdAt, createdAt.plus(validityPeriod));
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiredAt);
    }

    public boolean isValid(Instant now) {
        return !now.isBefore(createdAt) && !isExpired(now);
    }
}
