package com.northgate.insurance.rating.internal.adapter.out.persistence.entities;

import java.util.Optional;

import org.springframework.data.repository.Repository;

public interface MarketConfigurationJpaRepository
        extends Repository<MarketConfigurationEntity, MarketConfigurationEntityId> {

    Optional<MarketConfigurationEntity> findById(
            MarketConfigurationEntityId id);

    boolean existsById(
            MarketConfigurationEntityId id);
}
