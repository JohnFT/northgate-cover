package com.northgate.simple.rating.common.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A period in which one market version is in force for its currency:
 * validFrom <= t < validTo (validTo null = open-ended). Shared main backend table;
 * its trigger forbids overlaps and rewriting the past.
 */
@Entity
@Table(schema = "write_model", name = "market_activations")
public class MarketPeriod {

    @Id
    private UUID id;
    private String marketId;
    private int version;
    @Column(columnDefinition = "bpchar(3)")
    private String currency;
    private Instant validFrom;
    private Instant validTo;
    private UUID createdBy;
    private Instant createdAt;
    private UUID endedBy;
    private Instant endedAt;

    protected MarketPeriod() {
    }

    public MarketPeriod(UUID id, String marketId, int version, String currency, Instant validFrom, Instant validTo,
            UUID createdBy, Instant createdAt) {
        this.id = id;
        this.marketId = marketId;
        this.version = version;
        this.currency = currency;
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    /** Shortens the period to {@code end}. */
    public void endAt(Instant end, UUID by, Instant at) {
        this.validTo = end;
        this.endedBy = by;
        this.endedAt = at;
    }

    public UUID id() { return id; }
    public String marketId() { return marketId; }
    public int version() { return version; }
    public String currency() { return currency.trim(); }
    public Instant validFrom() { return validFrom; }
    public Instant validTo() { return validTo; }
    public UUID createdBy() { return createdBy; }
    public Instant createdAt() { return createdAt; }
    public UUID endedBy() { return endedBy; }
    public Instant endedAt() { return endedAt; }
}
