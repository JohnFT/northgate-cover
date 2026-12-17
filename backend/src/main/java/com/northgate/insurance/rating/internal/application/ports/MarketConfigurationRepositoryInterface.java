package com.northgate.insurance.rating.internal.application.ports;

import java.util.Optional;

import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;

public interface MarketConfigurationRepositoryInterface {
    Optional<MarketConfiguration> findById(
            MarketConfigurationId id);

    void append(
            MarketConfiguration configuration);
}
