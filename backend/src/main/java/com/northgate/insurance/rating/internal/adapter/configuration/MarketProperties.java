package com.northgate.insurance.rating.internal.adapter.configuration;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfiguration;

@ConfigurationProperties(prefix = "northgate.market")
public record MarketProperties(String marketId,
        int version,
        Currency currency,
        BigDecimal minimumInsuredValue,
        BigDecimal maximumInsuredValue,
        BigDecimal minimumPremium,
        BigDecimal riskLoadingThreshold,
        BigDecimal riskLoadingFactor,
        BigDecimal manualReviewThreshold,
        Map<BusinessType, BigDecimal> rates) {

    public MarketConfiguration toDomain() {
        return new MarketConfiguration(marketId, version, currency, minimumInsuredValue, maximumInsuredValue,
                minimumPremium, riskLoadingThreshold, riskLoadingFactor, manualReviewThreshold, rates);
    }

}
