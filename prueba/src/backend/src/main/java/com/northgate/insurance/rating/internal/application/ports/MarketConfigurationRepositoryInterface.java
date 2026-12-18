package com.northgate.insurance.rating.internal.application.ports;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;

public interface MarketConfigurationRepositoryInterface {

    Optional<MarketConfiguration> findById(MarketConfigurationId id);

    /** Every version of every market, with who created it (null for the initial ones). */
    List<StoredMarketConfiguration> findAll();

    /** Highest version of the market, 0 when it has none. */
    int latestVersion(String marketId);

    void append(MarketConfiguration configuration, UUID createdBy);

    record StoredMarketConfiguration(MarketConfiguration configuration, UUID createdBy, java.time.Instant createdAt) {}
}
