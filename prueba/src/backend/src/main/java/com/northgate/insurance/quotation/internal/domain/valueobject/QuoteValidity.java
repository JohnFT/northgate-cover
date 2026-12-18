package com.northgate.insurance.quotation.internal.domain.valueobject;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public record QuoteValidity(Instant createdAt, Instant expiredAt) {
    private static final Duration MAX_VALIDITY_PERIOD = Duration.ofDays(30);

    public QuoteValidity {
        if (createdAt == null || expiredAt == null) {
            throw new BusinessException(ErrorCode.INVALID_QUOTE_VALIDITY,
                    "Validity dates are required");
        }

        if (!expiredAt.isAfter(createdAt)) {
            throw new BusinessException(ErrorCode.INVALID_QUOTE_VALIDITY,
                    "Expiration date must be after creation date");
        }

        if (expiredAt.isAfter(createdAt.plus(MAX_VALIDITY_PERIOD))) {
            throw new BusinessException(
                    ErrorCode.INVALID_QUOTE_VALIDITY,
                    "Quote validity cannot exceed 30 days");
        }
    }

    public static QuoteValidity create(Instant createdAt) {
        return create(createdAt, MAX_VALIDITY_PERIOD);
    }

    public static QuoteValidity create(Instant createdAt, Duration validityPeriod) {

        Objects.requireNonNull(
                createdAt,
                "Creation date is required");

        Objects.requireNonNull(
                validityPeriod,
                "Validity period is required");

        if (validityPeriod.isNegative()
                || validityPeriod.isZero()
                || validityPeriod.compareTo(MAX_VALIDITY_PERIOD) > 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_QUOTE_VALIDITY,
                    "Quote validity must be greater than zero "
                            + "and cannot exceed 30 days");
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
