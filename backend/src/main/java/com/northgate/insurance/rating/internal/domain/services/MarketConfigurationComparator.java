package com.northgate.insurance.rating.internal.domain.services;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfiguration;

public class MarketConfigurationComparator {

    public boolean areEquivalent(
            MarketConfiguration first,
            MarketConfiguration second) {
        Objects.requireNonNull(first);
        Objects.requireNonNull(second);

        return first.id().equals(second.id()) && first.currency().equals(second.currency())
                && sameValue(first.minimumInsuredValue(), second.minimumInsuredValue())
                && sameValue(first.minimumPremium(), second.minimumPremium())
                && sameValue(first.maximumInsuredValue(), second.maximumInsuredValue())
                && sameValue(first.riskLoadingThreshold(), second.riskLoadingThreshold())
                && sameValue(first.riskLoadingFactor(), second.riskLoadingFactor())
                && sameValue(first.manualReviewThreshold(), second.manualReviewThreshold())
                && sameRates(first.rates(), second.rates());

    }

    private boolean sameValue(
            BigDecimal first,
            BigDecimal second) {
        return first.compareTo(second) == 0;
    }

    private boolean sameRates(
            Map<BusinessType, BigDecimal> first,
            Map<BusinessType, BigDecimal> second) {
        if (!first.keySet().equals(second.keySet())) {
            return false;
        }

        return first.entrySet()
                .stream()
                .allMatch(entry -> sameValue(
                        entry.getValue(),
                        second.get(entry.getKey())));
    }
}
