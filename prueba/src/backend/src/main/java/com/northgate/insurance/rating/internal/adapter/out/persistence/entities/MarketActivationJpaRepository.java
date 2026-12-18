package com.northgate.insurance.rating.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MarketActivationJpaRepository extends JpaRepository<MarketActivationEntity, UUID> {

    @Query(value = """
            SELECT * FROM write_model.market_activations
            WHERE currency = :currency AND valid_from <= :at AND (valid_to IS NULL OR valid_to > :at)
            """, nativeQuery = true)
    Optional<MarketActivationEntity> findInForce(@Param("currency") String currency, @Param("at") Instant at);

    @Query(value = """
            SELECT * FROM write_model.market_activations
            WHERE valid_from <= :at AND (valid_to IS NULL OR valid_to > :at)
            ORDER BY currency
            """, nativeQuery = true)
    List<MarketActivationEntity> findAllInForce(@Param("at") Instant at);

    @Query(value = "SELECT * FROM write_model.market_activations ORDER BY currency, valid_from", nativeQuery = true)
    List<MarketActivationEntity> findAllOrdered();

    @Query(value = """
            SELECT * FROM write_model.market_activations
            WHERE currency = :currency AND id <> :excluded
              AND tstzrange(valid_from, valid_to) && tstzrange(CAST(:from AS timestamptz), CAST(:to AS timestamptz))
            ORDER BY valid_from
            """, nativeQuery = true)
    List<MarketActivationEntity> findOverlapping(@Param("currency") String currency, @Param("from") Instant from,
            @Param("to") Instant to, @Param("excluded") UUID excluded);

    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(:key))) AS locked", nativeQuery = true)
    Integer advisoryLock(@Param("key") String key);
}
