package com.northgate.insurance.rating.internal.application.services;

import java.util.Objects;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.internal.application.exceptions.MarketConfigurationConflictException;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.rating.internal.domain.services.MarketConfigurationComparator;

public class MarketConfigurationInitializer {

    private final MarketConfigurationProviderInterface provider;
    private final MarketConfigurationRepositoryInterface repostory;
    private final MarketConfigurationComparator comparator;

    public MarketConfigurationInitializer(MarketConfigurationProviderInterface provider,
            MarketConfigurationRepositoryInterface repostory, MarketConfigurationComparator comparator) {
        this.provider = Objects.requireNonNull(provider);
        this.repostory = Objects.requireNonNull(repostory);
        this.comparator = Objects.requireNonNull(comparator);
    }

    @Transactional
    public void initialize() {
        var currentConfiguration = provider.getConfiguration();
        var existingConfiguration = repostory.findById(currentConfiguration.id());

        if (existingConfiguration.isEmpty()) {
            repostory.append(currentConfiguration);
            return;
        }

        if (!comparator.areEquivalent(currentConfiguration, existingConfiguration.get())) {
            throw new MarketConfigurationConflictException(currentConfiguration.id());
        }
    }
}
