package com.northgate.simple.rating.base.marshaller;

import java.util.List;

import com.northgate.simple.rating.base.dto.response.MarketResponse;
import com.northgate.simple.rating.base.dto.response.MarketsResponse;
import com.northgate.simple.rating.common.model.Market;

/** Market configuration → endpoint response. */
public final class MarketMarshaller {

    private MarketMarshaller() {
    }

    public static MarketsResponse toResponse(String defaultCurrency, List<Market> markets, int startDateWindowDays,
            int coverageMonths) {
        return new MarketsResponse(defaultCurrency, markets.stream()
                .map(m -> new MarketResponse(m.currency(), m.id(), m.version(), m.minimumInsuredValue(),
                        m.maximumInsuredValue(), m.minimumPremium(), m.riskLoadingThreshold(), m.riskLoadingFactor(),
                        m.manualReviewThreshold(), m.rates(), startDateWindowDays, coverageMonths))
                .toList());
    }
}
