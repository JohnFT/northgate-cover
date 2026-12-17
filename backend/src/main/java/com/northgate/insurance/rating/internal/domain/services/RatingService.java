package com.northgate.insurance.rating.internal.domain.services;

import java.math.BigDecimal;
import java.util.Objects;

import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;

public class RatingService implements RatingServiceInterface {

    private static final BigDecimal RATING_UNIT = BigDecimal.valueOf(1000);

    private final MarketConfiguration configuration;

    public RatingService(MarketConfiguration configuration) {
        this.configuration = Objects.requireNonNull(configuration);
    }

    @Override
    public Money calculatePremium(
            BusinessType businessType,
            InsuredValue insuredValue) {

        return calculatePremium(
                businessType,
                insuredValue,
                configuration);
    }

    @Override
    public Money calculatePremium(
            BusinessType businessType,
            InsuredValue insuredValue,
            MarketConfiguration configuration) {

        Objects.requireNonNull(businessType);
        Objects.requireNonNull(configuration);

        validateInsuredValue(insuredValue, configuration);

        BigDecimal rate = configuration.rateFor(businessType);

        BigDecimal premium = insuredValue.amount()
                .divide(RATING_UNIT)
                .multiply(rate);

        if (insuredValue.amount().compareTo(
                configuration.riskLoadingThreshold()) > 0) {

            premium = premium.multiply(
                    configuration.riskLoadingFactor());
        }

        premium = premium.max(configuration.minimumPremium());

        return new Money(premium, configuration.currency());
    }

    private void validateInsuredValue(
            InsuredValue insuredValue,
            MarketConfiguration configuration) {

        if (insuredValue == null) {
            throw new IllegalArgumentException(
                    "Insured value is required.");
        }

        if (!configuration.currency().equals(insuredValue.currency())) {
            throw new IllegalArgumentException(
                    "Invalid currency for market.");
        }

        BigDecimal amount = insuredValue.amount();

        if (amount.compareTo(configuration.minimumInsuredValue()) < 0
                || amount.compareTo(configuration.maximumInsuredValue()) > 0) {

            throw new IllegalArgumentException(
                    "Insured value is outside allowed range.");
        }
    }
}