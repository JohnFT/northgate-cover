package com.northgate.insurance.rating.internal.adapter.out.persistence.entities;

import java.util.Optional;

import org.springframework.data.repository.Repository;

public interface MarketConfigurationJpaRepository
        extends Repository<MarketConfigurationEntity, MarketConfigurationEntityId> {

    Optional<MarketConfigurationEntity> findById(
            MarketConfigurationEntityId id);

    @org.springframework.data.jpa.repository.Query(value = """
            SELECT * FROM write_model.market_configurations ORDER BY market_id, version
            """, nativeQuery = true)
    java.util.List<MarketConfigurationEntity> findAllOrdered();

    @org.springframework.data.jpa.repository.Query(value = """
            SELECT COALESCE(MAX(version), 0) FROM write_model.market_configurations WHERE market_id = :marketId
            """, nativeQuery = true)
    int latestVersion(@org.springframework.data.repository.query.Param("marketId") String marketId);

    boolean existsById(
            MarketConfigurationEntityId id);
}
