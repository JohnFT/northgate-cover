package com.northgate.insurance.rating.internal.adapter.configuration.providers;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.MarketConfiguration;

public class MarketConfigurationProvider implements MarketConfigurationProviderInterface {

    private final MarketConfiguration configuration;

    public MarketConfigurationProvider(MarketConfiguration configuration) {
        this.configuration = configuration;
    }

    @Override
    public MarketConfiguration getConfiguration() {

        return this.configuration;
    }
}
