package com.northgate.insurance.rating.internal.application.ports;

import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.rating.internal.domain.models.MarketActivation;

public interface MarketActivationRepositoryInterface {

    /** The period in force for the currency at that instant, if any. */
    Optional<MarketActivation> findInForce(Currency currency, Instant at);

    /** Every period in force at that instant, one per currency at most. */
    List<MarketActivation> findAllInForce(Instant at);

    List<MarketActivation> findAll();

    Optional<MarketActivation> findById(UUID id);

    /** Serializes the changes of one currency until the transaction ends (same lock as the database guard). */
    void lockCurrency(Currency currency);

    /** Periods of the currency that overlap [from, to) (to null = open-ended), except {@code excluded}. */
    List<MarketActivation> findOverlapping(Currency currency, Instant from, Instant to, UUID excluded);

    void insert(MarketActivation activation);

    void updateEnd(MarketActivation activation);

    void delete(UUID id);
}
