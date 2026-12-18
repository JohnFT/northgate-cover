package com.northgate.simple.policy.base.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.shared.dto.MoneyResponse;

public record PolicyVersionResponse(long versionNumber, Long previousVersionNumber, long aggregateVersion,
        MoneyResponse insuredValue, MoneyResponse annualPremium, LocalDate effectiveDate, String reason,
        Instant createdAt, UUID createdBy, Instant withdrawnAt, UUID withdrawnBy, String withdrawalReason) {
}
