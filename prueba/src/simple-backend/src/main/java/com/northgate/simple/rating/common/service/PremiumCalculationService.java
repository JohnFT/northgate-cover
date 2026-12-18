package com.northgate.simple.rating.common.service;

import com.northgate.simple.shared.constants.Enums.BusinessType;

import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.rating.common.model.PremiumBreakdown;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.shared.util.Money;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Annual premium = insured value / 1000 × rate (per mille); × risk loading factor
 * when the value is strictly above the threshold; never below the minimum premium.
 */
public final class PremiumCalculationService {

    private static final BigDecimal PER_MILLE = BigDecimal.valueOf(1000);

    private PremiumCalculationService() {
    }

    public static PremiumBreakdown price(Market market, BusinessType type, BigDecimal insuredValue) {
        validateInsuredValue(market, insuredValue);
        BigDecimal rate = market.rateFor(type);
        BigDecimal base = insuredValue.multiply(rate).divide(PER_MILLE);
        boolean loaded = insuredValue.compareTo(market.riskLoadingThreshold()) > 0;
        BigDecimal withLoading = loaded ? base.multiply(market.riskLoadingFactor()) : base;
        BigDecimal premium = withLoading.max(market.minimumPremium());
        return new PremiumBreakdown(
                Money.round(insuredValue),
                rate,
                Money.round(base),
                Money.round(withLoading.subtract(base)),
                loaded,
                Money.round(premium.subtract(withLoading)),
                Money.round(premium),
                insuredValue.compareTo(market.manualReviewThreshold()) > 0);
    }

    public static void validateInsuredValue(Market market, BigDecimal insuredValue) {
        if (insuredValue.compareTo(market.minimumInsuredValue()) < 0
                || insuredValue.compareTo(market.maximumInsuredValue()) > 0) {
            throw ApiException.invalid("INVALID_INSURED_VALUE", "Insured value is outside market limits",
                    Map.of("minimum", market.minimumInsuredValue(), "maximum", market.maximumInsuredValue(),
                            "currency", market.currency()));
        }
    }
}
