package com.northgate.simple.policy.common.model;

import java.time.LocalDate;
import java.util.UUID;

/** Optional policy search filters (null = any), evaluated on asOf. */
public record PolicyFilter(String status, String policyNumber, String businessName, String businessType,
        UUID quoteId, LocalDate asOf) {
}
