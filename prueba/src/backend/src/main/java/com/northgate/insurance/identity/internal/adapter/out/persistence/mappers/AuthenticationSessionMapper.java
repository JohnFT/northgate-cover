package com.northgate.insurance.identity.internal.adapter.out.persistence.mappers;

import java.util.Objects;

import com.northgate.insurance.identity.internal.adapter.out.persistence.entities.AuthenticationSessionEntity;
import com.northgate.insurance.identity.internal.domain.aggregates.AuthenticationSession;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

public class AuthenticationSessionMapper {

    public AuthenticationSession toDomain(
            AuthenticationSessionEntity entity) {

        Objects.requireNonNull(entity);

        return AuthenticationSession.rehydrate(
                SessionId.of(entity.getId()),
                UserId.of(entity.getUserId().toString()),
                new RefreshTokenHash(
                        entity.getRefreshTokenHash()),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getRefreshTokenExpiresAt(),
                entity.getLastRefreshedAt(),
                entity.getRevokedAt(),
                entity.getRevokedBy() == null
                        ? null
                        : UserId.of(entity.getRevokedBy().toString()),
                entity.getRevocationReason() == null
                        ? null
                        : SessionRevocationReason.valueOf(
                                entity.getRevocationReason()),
                entity.getVersion());
    }

    public AuthenticationSessionEntity toEntity(
            AuthenticationSession session) {

        Objects.requireNonNull(session);

        return new AuthenticationSessionEntity(
                session.getId().value(),
                session.getUserId().value(),
                session.getRefreshTokenHash().value(),
                session.getCreatedAt(),
                session.getExpiresAt(),
                session.getRefreshTokenExpiresAt(),
                session.getLastRefreshedAt(),
                session.getRevokedAt(),
                session.getRevokedBy() == null
                        ? null
                        : session.getRevokedBy().value(),
                session.getRevocationReason() == null
                        ? null
                        : session.getRevocationReason().name(),
                session.getVersion());
    }

    public void updateEntity(
            AuthenticationSessionEntity entity,
            AuthenticationSession session) {

        Objects.requireNonNull(entity);
        Objects.requireNonNull(session);

        if (!entity.getId().equals(session.getId().value())) {

            throw new IllegalArgumentException(
                    "Authentication session identifier mismatch");
        }

        entity.update(
                session.getRefreshTokenHash().value(),
                session.getRefreshTokenExpiresAt(),
                session.getLastRefreshedAt(),
                session.getRevokedAt(),
                session.getRevokedBy() == null
                        ? null
                        : session.getRevokedBy().value(),
                session.getRevocationReason() == null
                        ? null
                        : session.getRevocationReason().name(),
                session.getVersion());
    }
}