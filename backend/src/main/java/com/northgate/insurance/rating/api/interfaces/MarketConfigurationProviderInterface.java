package com.northgate.insurance.rating.api.interfaces;

import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;

public interface MarketConfigurationProviderInterface {

    MarketConfiguration getConfiguration();

    MarketConfiguration getConfiguration(
            MarketConfigurationId id);
}