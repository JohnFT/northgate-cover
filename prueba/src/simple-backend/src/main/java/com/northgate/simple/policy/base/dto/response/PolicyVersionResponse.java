package com.northgate.simple.policy.base.dto.response;

import com.northgate.simple.shared.dto.MoneyResponse;

import java.time.Instant;
import java.time.LocalDate;

public record PolicyVersionResponse(int versionNumber, MoneyResponse insuredValue, MoneyResponse annualPremium,
        LocalDate effectiveDate, String reason, Instant createdAt) {
}
