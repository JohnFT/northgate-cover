package com.northgate.insurance.rating.internal.adapter.configuration.providers;

import java.time.Clock;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.ports.MarketActivationRepositoryInterface;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Markets come from the database: the version in force now for each currency
 * (write_model.market_activations). Stored quotes and policies resolve their
 * exact version by id, whether it is still in force or not.
 */
public class MarketConfigurationProvider implements MarketConfigurationProviderInterface {

    private final Currency defaultCurrency;
    private final MarketConfigurationRepositoryInterface configurations;
    private final MarketActivationRepositoryInterface activations;
    private final Clock clock;

    public MarketConfigurationProvider(Currency defaultCurrency, MarketConfigurationRepositoryInterface configurations,
            MarketActivationRepositoryInterface activations, Clock clock) {
        this.defaultCurrency = Objects.requireNonNull(defaultCurrency);
        this.configurations = Objects.requireNonNull(configurations);
        this.activations = Objects.requireNonNull(activations);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public List<MarketConfiguration> availableConfigurations() {
        return activations.findAllInForce(clock.instant()).stream()
                .map(a -> getConfiguration(a.configurationId()))
                .sorted(Comparator.comparing((MarketConfiguration m) -> !m.currency().equals(defaultCurrency))
                        .thenComparing(m -> m.currency().getCurrencyCode()))
                .toList();
    }

    @Override
    public MarketConfiguration getConfiguration(Currency currency) {
        return activations.findInForce(currency, clock.instant())
                .map(a -> getConfiguration(a.configurationId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNSUPPORTED_CURRENCY,
                        "No market configuration in force for " + currency.getCurrencyCode()));
    }

    /** The default currency's market, or the first one in force when it has none. */
    @Override
    public MarketConfiguration getConfiguration() {
        return availableConfigurations().stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNSUPPORTED_CURRENCY,
                        "No market configuration in force"));
    }

    @Override
    public MarketConfiguration getConfiguration(MarketConfigurationId id) {
        return configurations.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MARKET_CONFIGURATION_NOT_FOUND,
                        "Market configuration not found: " + id));
    }
}
