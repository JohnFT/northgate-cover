package com.northgate.simple.quotation.base.marshaller;

import com.northgate.simple.shared.constants.Enums.ReviewStatus;

import com.northgate.simple.quotation.base.dto.response.QuoteResponse;
import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.quotation.common.service.QuoteStatusService;
import com.northgate.simple.shared.dto.MoneyResponse;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Quote entity → endpoint response. */
public final class QuoteMarshaller {

    private QuoteMarshaller() {
    }

    public static QuoteResponse toResponse(Quote q, Map<UUID, String> names, Instant now) {
        return new QuoteResponse(q.id(), q.businessName(), q.businessIdType(), q.businessIdNumber(),
                q.businessType(), new MoneyResponse(q.insuredValue(), q.currency()),
                new MoneyResponse(q.annualPremium(), q.currency()), q.startDate(), QuoteStatusService.status(q, now),
                q.reviewStatus(), !ReviewStatus.NOT_REQUIRED.name().equals(q.reviewStatus()), q.reason(),
                q.createdAt(), names.get(q.createdBy()), q.expiresAt(), q.reviewedAt(), names.get(q.reviewedBy()),
                q.reviewReason(), q.marketId(), q.marketVersion(), q.policyId(), q.origin());
    }
}
