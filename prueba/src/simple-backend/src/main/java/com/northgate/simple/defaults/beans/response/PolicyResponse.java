package com.northgate.simple.defaults.beans.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PolicyResponse(
        UUID id,
        String policyNumber,
        UUID quoteId,
        String businessName,
        String businessType,
        String status,
        LocalDate startDate,
        LocalDate endDate,
        MoneyResponse currentInsuredValue,
        MoneyResponse currentAnnualPremium,
        LocalDate scheduledCancellationDate,
        Instant issuedAt,
        String issuedByName,
        String marketId,
        int marketVersion,
        String origin) {
}
