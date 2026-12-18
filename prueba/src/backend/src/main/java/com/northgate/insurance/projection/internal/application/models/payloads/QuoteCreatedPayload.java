package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.Currency;

import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;

/** {@code quote.quote.created}, schema version 1. */
public record QuoteCreatedPayload(
        String businessName,
        String businessIdType,
        String businessIdNumber,
        String businessType,
        BigDecimal insuredValue,
        BigDecimal annualPremium,
        String currency,
        LocalDate startDate,
        Instant expiredAt,
        String status,
        QuoteReviewStatus reviewStatus,
        String marketId,
        Integer marketVersion,
        /** Nullable: events published before it was added do not carry it. */
        UUID createdBy) {

    public QuoteCreatedPayload {
        requiredText(businessName, "businessName");
        requiredText(businessType, "businessType");
        positive(insuredValue, "insuredValue");
        positive(annualPremium, "annualPremium");
        requireCurrency(currency);
        required(startDate, "startDate");
        required(expiredAt, "expiredAt");
        required(reviewStatus, "reviewStatus");
        requiredText(marketId, "marketId");
        required(marketVersion, "marketVersion");

        if (!"OPEN".equals(status)) {
            throw new IllegalArgumentException("A created quote must be OPEN");
        }

        if (reviewStatus.isDecision()) {
            throw new IllegalArgumentException("A created quote cannot be reviewed already");
        }
    }

    public Currency currencyUnit() {
        return Currency.getInstance(currency);
    }
}
