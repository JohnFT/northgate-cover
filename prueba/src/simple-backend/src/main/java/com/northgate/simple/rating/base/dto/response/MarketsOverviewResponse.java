package com.northgate.simple.rating.base.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** GET /api/markets: every version and every period (schema MarketsOverview). */
public record MarketsOverviewResponse(Instant now, List<Version> versions, List<Period> periods) {

    public record Version(String marketId, int version, String currency, BigDecimal minimumInsuredValue,
            BigDecimal maximumInsuredValue, BigDecimal minimumPremium, BigDecimal riskLoadingThreshold,
            BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold, Map<String, BigDecimal> rates,
            Instant createdAt, UUID createdBy) {}

    public record Period(UUID activationId, String marketId, int version, String currency, Instant validFrom,
            Instant validTo, String status, Instant createdAt, UUID createdBy, Instant endedAt, UUID endedBy) {}
}
