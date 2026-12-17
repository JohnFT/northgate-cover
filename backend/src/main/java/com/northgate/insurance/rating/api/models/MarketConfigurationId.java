
package com.northgate.insurance.rating.api.models;

public record MarketConfigurationId(
        String marketId,
        int version) {

    public MarketConfigurationId {

        if (marketId == null || marketId.isBlank()) {
            throw new IllegalArgumentException(
                    "Market ID is required");
        }

        if (version < 1) {
            throw new IllegalArgumentException(
                    "Market version must be greater than zero");
        }

        marketId = marketId.strip();
    }

    public MarketConfigurationId id() {
        return new MarketConfigurationId(
                marketId,
                version);
    }

    @Override
    public String toString() {
        return marketId + ":" + version;
    }
}