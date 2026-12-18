package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementType;

/** One entry of {@code policy.premium.movements.registered}, schema version 1. */
public record PremiumMovementPayload(
        UUID movementId,
        UUID policyId,
        PremiumMovementType type,
        BigDecimal amount,
        String currency,
        LocalDate effectiveDate,
        Instant createdAt,
        UUID performedBy,
        String reason,
        Long policyVersionNumber,
        UUID cancellationId,
        UUID relatedMovementId,
        Long aggregateVersion) {

    public PremiumMovementPayload {
        required(movementId, "movementId");
        required(policyId, "policyId");
        required(type, "type");
        required(amount, "amount");
        requireCurrency(currency);
        required(effectiveDate, "effectiveDate");
        required(createdAt, "createdAt");
        required(performedBy, "performedBy");
        requiredText(reason, "reason");
        required(aggregateVersion, "aggregateVersion");
    }

    public Currency currencyUnit() {
        return Currency.getInstance(currency);
    }
}
