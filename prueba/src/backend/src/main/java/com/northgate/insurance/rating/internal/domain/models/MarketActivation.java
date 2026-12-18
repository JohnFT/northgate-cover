package com.northgate.insurance.rating.internal.domain.models;

import java.time.Instant;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.rating.api.models.MarketConfigurationId;

/**
 * A period in which one market configuration version is in force for its
 * currency: {@code validFrom <= t < validTo} ({@code validTo} null = open-ended).
 */
public record MarketActivation(UUID id, MarketConfigurationId configurationId, Currency currency,
        Instant validFrom, Instant validTo, UUID createdBy, Instant createdAt, UUID endedBy, Instant endedAt) {

    public enum Status { SCHEDULED, ACTIVE, ENDED }

    public MarketActivation {
        Objects.requireNonNull(id);
        Objects.requireNonNull(configurationId);
        Objects.requireNonNull(currency);
        Objects.requireNonNull(validFrom);
        Objects.requireNonNull(createdAt);
        if (validTo != null && !validTo.isAfter(validFrom)) {
            throw new IllegalArgumentException("validTo must be after validFrom");
        }
    }

    public Status statusAt(Instant now) {
        if (now.isBefore(validFrom)) {
            return Status.SCHEDULED;
        }
        return validTo == null || now.isBefore(validTo) ? Status.ACTIVE : Status.ENDED;
    }

    /** Same period shortened to {@code end}. */
    public MarketActivation endAt(Instant end, UUID by, Instant at) {
        return new MarketActivation(id, configurationId, currency, validFrom, end, createdBy, createdAt, by, at);
    }
}
