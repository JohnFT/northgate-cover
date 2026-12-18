package com.northgate.simple.quotation.base.marshaller;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.northgate.simple.quotation.base.dto.response.QuoteCommandResponse;
import com.northgate.simple.quotation.base.dto.response.QuoteSimulationResponse;
import com.northgate.simple.quotation.base.dto.response.QuoteViewResponse;
import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.quotation.common.service.QuoteStatusService;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.rating.common.model.PremiumBreakdown;
import com.northgate.simple.shared.constants.Enums.ReviewStatus;
import com.northgate.simple.shared.dto.MoneyResponse;

/** Quote entity and rating results → endpoint responses. */
public final class QuoteMarshaller {

    private QuoteMarshaller() {
    }

    public static QuoteViewResponse toView(Quote q, Map<UUID, String> names, Instant now) {
        Instant lastChange = q.issuedAt() != null ? q.issuedAt() : q.reviewedAt() != null ? q.reviewedAt() : q.createdAt();
        return new QuoteViewResponse(q.id(), QuoteStatusService.status(q, now), q.reviewStatus(),
                !ReviewStatus.NOT_REQUIRED.name().equals(q.reviewStatus()), q.businessName(), q.businessIdType(),
                q.businessIdNumber(), q.businessType(), new MoneyResponse(q.insuredValue(), q.currency()),
                new MoneyResponse(q.annualPremium(), q.currency()), q.marketId(), q.marketVersion(), q.startDate(),
                q.createdAt(), q.createdAt(), q.createdBy(), names.get(q.createdBy()), q.expiresAt(), q.reviewedAt(),
                q.reviewedBy(), names.get(q.reviewedBy()), q.reviewReason(), q.policyId(), q.issuedAt(), q.version(),
                lastChange);
    }

    public static QuoteCommandResponse toCommand(Quote q) {
        return new QuoteCommandResponse(q.id(), q.version());
    }

    public static QuoteSimulationResponse.Option toOption(PremiumBreakdown p) {
        return new QuoteSimulationResponse.Option(p.insuredValue(), p.basePremium(), p.riskLoading(),
                p.minimumPremiumAdjustment(), p.annualPremium(), p.riskLoadingApplied(), p.manualReviewRequired());
    }

    public static QuoteSimulationResponse toSimulation(Market m, int startDateWindowDays, int coverageMonths,
            java.util.List<QuoteSimulationResponse.Option> options) {
        return new QuoteSimulationResponse(m.id(), m.version(), m.currency(), m.minimumInsuredValue(),
                m.maximumInsuredValue(), m.minimumPremium(), m.riskLoadingThreshold(), m.riskLoadingFactor(),
                m.manualReviewThreshold(), startDateWindowDays, coverageMonths, options);
    }
}
