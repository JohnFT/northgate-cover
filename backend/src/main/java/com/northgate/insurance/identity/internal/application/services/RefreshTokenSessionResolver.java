package com.northgate.insurance.identity.internal.application.services;

import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.identity.internal.application.models.RefreshTokenSessionReference;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHistoryRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.ConsumedRefreshToken;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;

public class RefreshTokenSessionResolver {

    private final AuthenticationSessionRepositoryInterface sessionRepository;

    private final RefreshTokenHistoryRepositoryInterface historyRepository;

    public RefreshTokenSessionResolver(
            AuthenticationSessionRepositoryInterface sessionRepository,
            RefreshTokenHistoryRepositoryInterface historyRepository) {

        this.sessionRepository = Objects.requireNonNull(sessionRepository);

        this.historyRepository = Objects.requireNonNull(historyRepository);
    }

    public Optional<RefreshTokenSessionReference> resolve(
            RefreshTokenHash tokenHash) {

        Objects.requireNonNull(tokenHash);

        return findSessionId(tokenHash)

                .flatMap(sessionId -> sessionRepository

                        .findUserIdBySessionId(sessionId)

                        .map(userId -> new RefreshTokenSessionReference(
                                sessionId,
                                userId)));
    }

    private Optional<SessionId> findSessionId(
            RefreshTokenHash tokenHash) {

        return sessionRepository

                .findSessionIdByRefreshTokenHash(tokenHash)

                .or(() -> historyRepository

                        .findByTokenHash(tokenHash)

                        .map(ConsumedRefreshToken::sessionId));
    }
}