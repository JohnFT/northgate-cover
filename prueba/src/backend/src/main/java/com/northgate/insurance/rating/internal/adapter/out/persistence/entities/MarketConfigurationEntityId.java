package com.northgate.insurance.rating.internal.adapter.out.persistence.entities;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class MarketConfigurationEntityId implements Serializable {

    @Column(name = "market_id", nullable = false, length = 100)
    private String marketId;

    @Column(name = "version", nullable = false)
    private int version;

    protected MarketConfigurationEntityId() {
    }

    public MarketConfigurationEntityId(
            String marketId,
            int version) {
        this.marketId = Objects.requireNonNull(marketId);
        this.version = version;
    }

    public String getMarketId() {
        return marketId;
    }

    public int getVersion() {
        return version;
    }

    @Override
    public boolean equals(Object object) {

        if (this == object) {
            return true;
        }

        if (!(object instanceof MarketConfigurationEntityId other)) {
            return false;
        }

        return version == other.version
                && Objects.equals(marketId, other.marketId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(marketId, version);
    }
}