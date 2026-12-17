package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;

/** {@code policy.policy.issued}, schema version 1. */
public record PolicyIssuedPayload(
        UUID policyId,
        UUID quoteId,
        String policyNumber,
        String businessName,
        String businessType,
        BigDecimal insuredValue,
        BigDecimal annualPremium,
        String currency,
        LocalDate startDate,
        LocalDate endDate,
        Long versionNumber,
        String marketId,
        Integer marketVersion,
        Instant issuedAt,
        UUID issuedBy,
        String reason) {

    public PolicyIssuedPayload {
        required(policyId, "policyId");
        required(quoteId, "quoteId");
        requiredText(policyNumber, "policyNumber");
        requiredText(businessName, "businessName");
        requiredText(businessType, "businessType");
        positive(insuredValue, "insuredValue");
        positive(annualPremium, "annualPremium");
        requireCurrency(currency);
        required(startDate, "startDate");
        required(endDate, "endDate");
        requiredText(marketId, "marketId");
        required(marketVersion, "marketVersion");
        required(issuedAt, "issuedAt");
        required(issuedBy, "issuedBy");
        requiredText(reason, "reason");

        if (versionNumber == null || versionNumber != 1L) {
            throw new IllegalArgumentException("An issued policy starts at version 1");
        }

        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Policy term ends before it starts");
        }
    }

    public Currency currencyUnit() {
        return Currency.getInstance(currency);
    }
}
