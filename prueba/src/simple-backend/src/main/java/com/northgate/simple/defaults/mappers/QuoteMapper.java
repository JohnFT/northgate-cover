package com.northgate.simple.defaults.mappers;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.northgate.simple.defaults.beans.request.CreateQuoteRequest;
import com.northgate.simple.defaults.models.Enums.Origin;
import com.northgate.simple.defaults.models.Enums.QuoteStatus;
import com.northgate.simple.defaults.models.Enums.ReviewStatus;
import com.northgate.simple.defaults.models.Market;
import com.northgate.simple.defaults.models.PremiumBreakdown;
import com.northgate.simple.defaults.models.entity.Quote;

/** Request → Quote entity. */
public final class QuoteMapper {

    private QuoteMapper() {
    }

    public static Quote toEntity(CreateQuoteRequest request, Market market, PremiumBreakdown premium, int validityDays,
            UUID actor, Instant now) {
        var review = premium.manualReviewRequired() ? ReviewStatus.PENDING : ReviewStatus.NOT_REQUIRED;
        return new Quote(UUID.randomUUID(), request.businessName().strip(), request.businessIdType().name(),
                request.businessIdNumber().strip(), request.businessType().name(), premium.insuredValue(),
                premium.annualPremium(), market.currency(), market.id(), market.version(), request.startDate(),
                QuoteStatus.OPEN.name(), review.name(), null, null, null, request.reason().strip(), now, actor,
                now.plus(Duration.ofDays(validityDays)), null, Origin.SIMPLE.name());
    }
}
