package com.northgate.simple.rating.base.marshaller;

import java.time.Instant;
import java.util.List;

import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;
import com.northgate.simple.rating.common.entity.MarketPeriod;
import com.northgate.simple.rating.common.entity.MarketVersion;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.rating.common.service.MarketPeriodService;

/** Market versions and periods → the main backend's responses. */
public final class MarketAdminMarshaller {

    private MarketAdminMarshaller() {
    }

    public static MarketsOverviewResponse toOverview(Instant now, List<MarketsOverviewResponse.Version> versions,
            List<MarketPeriod> periods) {
        return new MarketsOverviewResponse(now, versions, periods.stream().map(p -> toPeriod(p, now)).toList());
    }

    public static MarketsOverviewResponse.Version toVersion(MarketVersion stored, Market m) {
        return new MarketsOverviewResponse.Version(m.id(), m.version(), m.currency(), m.minimumInsuredValue(),
                m.maximumInsuredValue(), m.minimumPremium(), m.riskLoadingThreshold(), m.riskLoadingFactor(),
                m.manualReviewThreshold(), m.rates(), stored.createdAt(), stored.createdBy());
    }

    public static MarketsOverviewResponse.Period toPeriod(MarketPeriod p, Instant now) {
        return new MarketsOverviewResponse.Period(p.id(), p.marketId(), p.version(), p.currency(), p.validFrom(),
                p.validTo(), MarketPeriodService.status(p, now).name(), p.createdAt(), p.createdBy(), p.endedAt(),
                p.endedBy());
    }
}
