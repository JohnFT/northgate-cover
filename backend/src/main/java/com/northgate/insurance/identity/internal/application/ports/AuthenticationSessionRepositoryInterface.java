package com.northgate.insurance.identity.internal.application.ports;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.northgate.insurance.identity.internal.domain.aggregates.AuthenticationSession;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

public interface AuthenticationSessionRepositoryInterface {

        Optional<AuthenticationSession> findById(
                        SessionId sessionId);

        Optional<AuthenticationSession> findByIdForUpdate(
                        SessionId sessionId);

        /**
         * Resolves the owner of a session without loading the session into the
         * persistence context, so that the session can be locked afterwards and
         * read in its latest committed state.
         */
        Optional<UserId> findUserIdBySessionId(
                        SessionId sessionId);

        Optional<SessionId> findSessionIdByRefreshTokenHash(
                        RefreshTokenHash refreshTokenHash);

        List<AuthenticationSession> findActiveByUserIdForUpdate(
                        UserId userId,
                        Instant now);

        boolean existsByRefreshTokenHash(
                        RefreshTokenHash refreshTokenHash);

        void save(AuthenticationSession session);
}