package com.northgate.insurance.rating.api.interfaces;

import java.util.Currency;
import java.util.List;

import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public interface MarketConfigurationProviderInterface {

    MarketConfiguration getConfiguration();

    MarketConfiguration getConfiguration(Currency currency);

    List<MarketConfiguration> availableConfigurations();

    default MarketConfiguration forCurrency(String code) {
        if (code == null) return getConfiguration();
        try {
            return getConfiguration(Currency.getInstance(code));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    ErrorCode.UNSUPPORTED_CURRENCY, "Unsupported currency");
        }
    }

    MarketConfiguration getConfiguration(
            MarketConfigurationId id);
}