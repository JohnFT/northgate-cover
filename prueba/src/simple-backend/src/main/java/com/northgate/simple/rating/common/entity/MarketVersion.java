package com.northgate.simple.rating.common.entity;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One immutable version of a market (the main backend's table, shared). The
 * rating values are stored as JSON, in the main backend's format.
 */
@Entity
@Immutable
@IdClass(MarketVersion.Key.class)
@Table(schema = "write_model", name = "market_configurations")
public class MarketVersion {

    public record Key(String marketId, int version) implements Serializable {
        public Key() {
            this(null, 0);
        }
    }

    @Id
    private String marketId;
    @Id
    private int version;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String configuration;
    private Instant createdAt;
    private UUID createdBy;

    protected MarketVersion() {
    }

    public MarketVersion(String marketId, int version, String configuration, Instant createdAt, UUID createdBy) {
        this.marketId = marketId;
        this.version = version;
        this.configuration = configuration;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
    }

    public String marketId() { return marketId; }
    public int version() { return version; }
    public String configuration() { return configuration; }
    public Instant createdAt() { return createdAt; }
    public UUID createdBy() { return createdBy; }
}
