package com.northgate.simple.rating.common.repository;

import com.northgate.simple.rating.common.entity.MarketPeriod;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MarketPeriodRepository extends JpaRepository<MarketPeriod, UUID> {

    @Query(value = """
            SELECT * FROM write_model.market_activations
            WHERE currency = :currency AND valid_from <= :at AND (valid_to IS NULL OR valid_to > :at)
            """, nativeQuery = true)
    Optional<MarketPeriod> findInForce(@Param("currency") String currency, @Param("at") Instant at);

    @Query(value = """
            SELECT * FROM write_model.market_activations
            WHERE valid_from <= :at AND (valid_to IS NULL OR valid_to > :at)
            """, nativeQuery = true)
    List<MarketPeriod> findAllInForce(@Param("at") Instant at);

    List<MarketPeriod> findAllByOrderByCurrencyAscValidFromAsc();

    /** Periods of the currency overlapping [from, to) (to null = open-ended). */
    @Query(value = """
            SELECT * FROM write_model.market_activations
            WHERE currency = :currency
              AND tstzrange(valid_from, valid_to) && tstzrange(CAST(:from AS timestamptz), CAST(:to AS timestamptz))
            ORDER BY valid_from
            """, nativeQuery = true)
    List<MarketPeriod> findOverlapping(@Param("currency") String currency, @Param("from") Instant from,
            @Param("to") Instant to);

    /** Same per-currency lock as the main backend and the table's trigger. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(:key))) AS locked", nativeQuery = true)
    Integer lock(@Param("key") String key);

    default void lockCurrency(String currency) {
        lock("market_activation:" + currency);
    }
}
