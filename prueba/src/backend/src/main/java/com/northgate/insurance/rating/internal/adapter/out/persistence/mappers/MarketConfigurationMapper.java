package com.northgate.insurance.rating.internal.adapter.out.persistence.mappers;

import java.time.Instant;
import java.util.Objects;

import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketConfigurationEntity;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketConfigurationEntityId;

import tools.jackson.databind.ObjectMapper;

public class MarketConfigurationMapper {

    private final ObjectMapper objectMapper;

    public MarketConfigurationMapper(
            ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    public MarketConfigurationEntityId toEntityId(
            MarketConfigurationId id) {
        Objects.requireNonNull(id);

        return new MarketConfigurationEntityId(
                id.marketId(),
                id.version());
    }

    public MarketConfigurationEntity toEntity(
            MarketConfiguration configuration,
            Instant createdAt,
            java.util.UUID createdBy) {
        Objects.requireNonNull(configuration);
        Objects.requireNonNull(createdAt);

        var entityId = toEntityId(configuration.id());

        var json = objectMapper.writeValueAsString(
                configuration);

        return new MarketConfigurationEntity(
                entityId,
                json,
                createdAt,
                createdBy);
    }

    public MarketConfiguration toDomain(
            MarketConfigurationEntity entity) {
        Objects.requireNonNull(entity);

        var configuration = objectMapper.readValue(
                entity.getConfiguration(),
                MarketConfiguration.class);

        var entityId = entity.getId();

        var expectedId = new MarketConfigurationId(
                entityId.getMarketId(),
                entityId.getVersion());

        if (!expectedId.equals(configuration.id())) {
            throw new IllegalStateException(
                    "Market configuration snapshot identity mismatch");
        }

        return configuration;
    }
}