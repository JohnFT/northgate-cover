package com.northgate.insurance.rating.internal.adapter.configuration.providers;

import java.util.Objects;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class MarketConfigurationProvider implements MarketConfigurationProviderInterface {

    private final MarketConfiguration configuration;
    private final MarketConfigurationRepositoryInterface repository;

    public MarketConfigurationProvider(MarketConfiguration configuration,
            MarketConfigurationRepositoryInterface repository) {
        this.configuration = configuration;
        this.repository = Objects.requireNonNull(repository);
    }

    @Override
    public MarketConfiguration getConfiguration() {
        return this.configuration;
    }

    @Override
    public MarketConfiguration getConfiguration(
            MarketConfigurationId id) {

        return repository
                .findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.MARKET_CONFIGURATION_NOT_FOUND,
                        "Market configuration not found: " + id));
    }
}
