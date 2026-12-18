package com.northgate.simple.bean.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PolicyVersion(UUID policyId, int versionNumber, BigDecimal insuredValue, BigDecimal annualPremium,
        LocalDate effectiveDate, String reason, Instant createdAt, UUID createdBy) {
}
