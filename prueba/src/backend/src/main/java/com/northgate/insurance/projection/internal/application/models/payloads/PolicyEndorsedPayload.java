package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;

/** {@code policy.policy.endorsed}, schema version 1. */
public record PolicyEndorsedPayload(
        UUID policyId,
        Long versionNumber,
        Long previousVersionNumber,
        BigDecimal previousInsuredValue,
        BigDecimal newInsuredValue,
        BigDecimal previousAnnualPremium,
        BigDecimal newAnnualPremium,
        String currency,
        LocalDate effectiveDate,
        UUID performedBy,
        String reason) {

    public PolicyEndorsedPayload {
        required(policyId, "policyId");
        required(versionNumber, "versionNumber");
        required(previousVersionNumber, "previousVersionNumber");
        positive(previousInsuredValue, "previousInsuredValue");
        positive(newInsuredValue, "newInsuredValue");
        positive(previousAnnualPremium, "previousAnnualPremium");
        positive(newAnnualPremium, "newAnnualPremium");
        requireCurrency(currency);
        required(effectiveDate, "effectiveDate");
        required(performedBy, "performedBy");
        requiredText(reason, "reason");

        if (versionNumber < 2 || previousVersionNumber < 1
                || previousVersionNumber >= versionNumber) {
            throw new IllegalArgumentException("Invalid endorsement version numbers");
        }
    }

    public Currency currencyUnit() {
        return Currency.getInstance(currency);
    }
}
