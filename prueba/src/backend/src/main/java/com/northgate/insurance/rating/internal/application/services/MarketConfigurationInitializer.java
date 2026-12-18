package com.northgate.insurance.rating.internal.application.services;

import java.util.Objects;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.internal.application.exceptions.MarketConfigurationConflictException;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.rating.internal.domain.services.MarketConfigurationComparator;

public class MarketConfigurationInitializer {

    private final MarketConfigurationProviderInterface provider;
    private final MarketConfigurationRepositoryInterface repository;
    private final MarketConfigurationComparator comparator;

    public MarketConfigurationInitializer(MarketConfigurationProviderInterface provider,
            MarketConfigurationRepositoryInterface repository, MarketConfigurationComparator comparator) {
        this.provider = Objects.requireNonNull(provider);
        this.repository = Objects.requireNonNull(repository);
        this.comparator = Objects.requireNonNull(comparator);
    }

    @Transactional
    public void initialize() {
        provider.availableConfigurations().forEach(this::register);
    }

    private void register(MarketConfiguration currentConfiguration) {
        var existingConfiguration = repository.findById(currentConfiguration.id());

        if (existingConfiguration.isEmpty()) {
            repository.append(currentConfiguration);
            return;
        }

        if (!comparator.areEquivalent(currentConfiguration, existingConfiguration.get())) {
            throw new MarketConfigurationConflictException(currentConfiguration.id());
        }
    }
}
