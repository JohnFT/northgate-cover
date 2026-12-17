package com.northgate.insurance.rating.internal.domain.services;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class RatingService implements RatingServiceInterface {

    private static final BigDecimal RATING_UNIT = BigDecimal.valueOf(1000);

    private final MarketConfigurationProviderInterface marketConfigurationProvider;

    public RatingService(
            MarketConfigurationProviderInterface marketConfigurationProvider) {

        this.marketConfigurationProvider = Objects.requireNonNull(
                marketConfigurationProvider,
                "Market configuration provider is required");
    }

    @Override
    public Money calculatePremium(
            BusinessType businessType,
            InsuredValue insuredValue) {

        return calculatePremium(
                businessType,
                insuredValue,
                marketConfigurationProvider.getConfiguration());
    }

    @Override
    public Money calculatePremium(
            BusinessType businessType,
            InsuredValue insuredValue,
            MarketConfiguration market) {

        Objects.requireNonNull(
                businessType,
                "Business type is required");

        Objects.requireNonNull(
                insuredValue,
                "Insured value is required");

        Objects.requireNonNull(
                market,
                "Market configuration is required");

        validateCurrency(
                insuredValue,
                market);

        validateInsuredValue(
                insuredValue,
                market);

        var rate = market.rateFor(businessType);

        var premium = insuredValue.amount()
                .divide(RATING_UNIT)
                .multiply(rate);

        if (insuredValue.amount().compareTo(
                market.riskLoadingThreshold()) > 0) {

            premium = premium.multiply(
                    market.riskLoadingFactor());
        }

        premium = premium.max(
                market.minimumPremium());

        return new Money(
                premium,
                market.currency());
    }

    private void validateCurrency(
            InsuredValue insuredValue,
            MarketConfiguration market) {

        if (!insuredValue.currency().equals(
                market.currency())) {

            throw new BusinessException(
                    ErrorCode.INVALID_CURRENCY,
                    "Insured value currency does not match market currency",
                    Map.of(
                            "expectedCurrency",
                            market.currency().getCurrencyCode(),
                            "actualCurrency",
                            insuredValue.currency().getCurrencyCode()));
        }
    }

    private void validateInsuredValue(
            InsuredValue insuredValue,
            MarketConfiguration market) {

        var amount = insuredValue.amount();

        if (amount.compareTo(
                market.minimumInsuredValue()) < 0
                || amount.compareTo(
                        market.maximumInsuredValue()) > 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value is outside market limits",
                    Map.of(
                            "minimum",
                            market.minimumInsuredValue(),
                            "maximum",
                            market.maximumInsuredValue(),
                            "currency",
                            market.currency().getCurrencyCode()));
        }
    }
}