package com.northgate.insurance.projection.internal.application.models.quote;

/**
 * Quote lifecycle as presented by the read model. Only OPEN and ISSUED are
 * stored; EXPIRED is evaluated from the expiration instant at query time, the
 * same way {@code Quote.getStatus(now)} derives it.
 */
public enum QuoteStatus {
    OPEN,
    ISSUED,
    EXPIRED;

    public boolean isStorable() {
        return this != EXPIRED;
    }
}
