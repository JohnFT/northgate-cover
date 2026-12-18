package com.northgate.insurance.rating.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "market_activations", schema = "write_model")
public class MarketActivationEntity {

    @Id
    private UUID id;
    @Column(name = "market_id", nullable = false, updatable = false)
    private String marketId;
    @Column(name = "version", nullable = false, updatable = false)
    private int version;
    @Column(name = "currency", nullable = false, updatable = false, columnDefinition = "bpchar(3)")
    private String currency;
    @Column(name = "valid_from", nullable = false, updatable = false)
    private Instant validFrom;
    @Column(name = "valid_to")
    private Instant validTo;
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "ended_by")
    private UUID endedBy;
    @Column(name = "ended_at")
    private Instant endedAt;

    protected MarketActivationEntity() {
    }

    public MarketActivationEntity(UUID id, String marketId, int version, String currency, Instant validFrom,
            Instant validTo, UUID createdBy, Instant createdAt, UUID endedBy, Instant endedAt) {
        this.id = id;
        this.marketId = marketId;
        this.version = version;
        this.currency = currency;
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.endedBy = endedBy;
        this.endedAt = endedAt;
    }

    public void end(Instant validTo, UUID endedBy, Instant endedAt) {
        this.validTo = validTo;
        this.endedBy = endedBy;
        this.endedAt = endedAt;
    }

    public UUID getId() { return id; }
    public String getMarketId() { return marketId; }
    public int getVersion() { return version; }
    public String getCurrency() { return currency; }
    public Instant getValidFrom() { return validFrom; }
    public Instant getValidTo() { return validTo; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public UUID getEndedBy() { return endedBy; }
    public Instant getEndedAt() { return endedAt; }
}
