package com.northgate.insurance.rating.internal.adapter.configuration.providers;

import java.util.Currency;
import java.util.List;
import java.util.Objects;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class MarketConfigurationProvider implements MarketConfigurationProviderInterface {

    private final MarketConfiguration configuration;
    private final List<MarketConfiguration> markets;

    private final MarketConfigurationRepositoryInterface repository;

    public MarketConfigurationProvider(MarketConfiguration configuration,
            MarketConfigurationRepositoryInterface repository) {
        this(configuration.currency(), List.of(configuration), repository);
    }

    public MarketConfigurationProvider(Currency currency, List<MarketConfiguration> markets,
            MarketConfigurationRepositoryInterface repository) {
        this.markets = List.copyOf(markets);
        if (markets.stream().map(MarketConfiguration::currency).distinct().count() != markets.size()) {
            throw new IllegalArgumentException("Duplicate market currency");
        }
        this.configuration = getConfiguration(currency);
        this.repository = Objects.requireNonNull(repository);
    }

    @Override
    public List<MarketConfiguration> availableConfigurations() {
        return markets;
    }

    @Override
    public MarketConfiguration getConfiguration(Currency currency) {
        return markets.stream().filter(m -> m.currency().equals(currency)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNSUPPORTED_CURRENCY, "Unsupported currency"));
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
