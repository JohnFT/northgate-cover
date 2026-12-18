package com.northgate.simple.rating.common.repository;

import com.northgate.simple.rating.common.entity.MarketVersion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MarketVersionRepository extends JpaRepository<MarketVersion, MarketVersion.Key> {

    List<MarketVersion> findAllByOrderByMarketIdAscVersionAsc();

    @Query(value = "SELECT COALESCE(MAX(version), 0) FROM write_model.market_configurations WHERE market_id = :marketId",
            nativeQuery = true)
    int latestVersion(@Param("marketId") String marketId);
}
