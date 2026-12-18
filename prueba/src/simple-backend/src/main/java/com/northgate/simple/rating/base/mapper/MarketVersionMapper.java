package com.northgate.simple.rating.base.mapper;

import java.util.LinkedHashMap;

import com.northgate.simple.rating.base.dto.request.CreateMarketVersionRequest;
import com.northgate.simple.rating.common.model.Market;

/** Request → the market version to store. */
public final class MarketVersionMapper {

    private MarketVersionMapper() {
    }

    public static Market toMarket(CreateMarketVersionRequest r, int version) {
        var rates = new LinkedHashMap<String, java.math.BigDecimal>();
        if (r.rates() != null) {
            r.rates().forEach((type, rate) -> rates.put(type.name(), rate));
        }
        return new Market(r.marketId(), version, r.currency(), r.minimumInsuredValue(), r.maximumInsuredValue(),
                r.minimumPremium(), r.riskLoadingThreshold(), r.riskLoadingFactor(), r.manualReviewThreshold(), rates);
    }
}
