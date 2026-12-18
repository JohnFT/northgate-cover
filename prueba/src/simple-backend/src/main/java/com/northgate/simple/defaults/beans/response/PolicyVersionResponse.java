package com.northgate.simple.defaults.beans.response;

import java.time.Instant;
import java.time.LocalDate;

public record PolicyVersionResponse(int versionNumber, MoneyResponse insuredValue, MoneyResponse annualPremium,
        LocalDate effectiveDate, String reason, Instant createdAt) {
}
