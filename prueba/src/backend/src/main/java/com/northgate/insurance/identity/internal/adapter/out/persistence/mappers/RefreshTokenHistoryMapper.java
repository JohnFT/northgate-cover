package com.northgate.insurance.identity.internal.adapter.out.persistence.mappers;

import java.util.Objects;

import com.northgate.insurance.identity.internal.adapter.out.persistence.entities.RefreshTokenHistoryEntity;
import com.northgate.insurance.identity.internal.domain.valueobjects.ConsumedRefreshToken;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;

public class RefreshTokenHistoryMapper {

    public ConsumedRefreshToken toDomain(
            RefreshTokenHistoryEntity entity) {

        Objects.requireNonNull(entity);

        return new ConsumedRefreshToken(
                new RefreshTokenHash(
                        entity.getTokenHash()),
                SessionId.of(entity.getSessionId()),
                entity.getConsumedAt(),
                entity.getOriginalExpiresAt(),
                entity.getAggregateVersion());
    }

    public RefreshTokenHistoryEntity toEntity(
            ConsumedRefreshToken consumedToken) {

        Objects.requireNonNull(consumedToken);

        return new RefreshTokenHistoryEntity(
                consumedToken.tokenHash().value(),
                consumedToken.sessionId().value(),
                consumedToken.consumedAt(),
                consumedToken.originalExpiresAt(),
                consumedToken.aggregateVersion());
    }
}