package com.northgate.simple.mapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.northgate.simple.bean.entity.Quote;
import com.northgate.simple.bean.model.Enums.QuoteStatus;
import com.northgate.simple.bean.model.Enums.ReviewStatus;
import com.northgate.simple.bean.response.MoneyResponse;
import com.northgate.simple.bean.response.QuoteResponse;

/** quotes row ↔ Quote ↔ QuoteResponse. */
public final class QuoteMapper {

    private QuoteMapper() {
    }

    /** OPEN quotes past their validity are reported as EXPIRED. */
    public static String status(Quote quote, Instant now) {
        boolean expired = QuoteStatus.OPEN.name().equals(quote.status()) && !now.isBefore(quote.expiresAt());
        return expired ? QuoteStatus.EXPIRED.name() : quote.status();
    }

    public static QuoteResponse toResponse(Quote q, Map<UUID, String> names, Instant now) {
        return new QuoteResponse(q.id(), q.businessName(), q.businessIdType(), q.businessIdNumber(),
                q.businessType(), new MoneyResponse(q.insuredValue(), q.currency()),
                new MoneyResponse(q.annualPremium(), q.currency()), q.startDate(), status(q, now),
                q.reviewStatus(), !ReviewStatus.NOT_REQUIRED.name().equals(q.reviewStatus()), q.reason(),
                q.createdAt(), names.get(q.createdBy()), q.expiresAt(), q.reviewedAt(), names.get(q.reviewedBy()),
                q.reviewReason(), q.marketId(), q.marketVersion(), q.policyId(), q.origin());
    }
}
