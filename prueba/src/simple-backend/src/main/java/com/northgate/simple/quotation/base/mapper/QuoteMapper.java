package com.northgate.simple.quotation.base.mapper;

import com.northgate.simple.shared.constants.Enums.QuoteStatus;
import com.northgate.simple.shared.constants.Enums.ReviewStatus;
import com.northgate.simple.shared.constants.Enums.Origin;

import com.northgate.simple.quotation.base.dto.request.CreateQuoteRequest;
import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.rating.common.model.PremiumBreakdown;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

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
