package com.northgate.insurance.rating.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.Objects;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Immutable
@Table(name = "market_configurations", schema = "write_model")
public class MarketConfigurationEntity {

    @EmbeddedId
    private MarketConfigurationEntityId id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "configuration", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String configuration;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", updatable = false)
    private java.util.UUID createdBy;

    protected MarketConfigurationEntity() {
    }

    public MarketConfigurationEntity(
            MarketConfigurationEntityId id,
            String configuration,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.configuration = Objects.requireNonNull(configuration);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public MarketConfigurationEntity(
            MarketConfigurationEntityId id,
            String configuration,
            Instant createdAt,
            java.util.UUID createdBy) {
        this(id, configuration, createdAt);
        this.createdBy = createdBy;
    }

    public java.util.UUID getCreatedBy() {
        return createdBy;
    }

    public MarketConfigurationEntityId getId() {
        return id;
    }

    public String getConfiguration() {
        return configuration;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}