package com.northgate.insurance.identity.internal.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.AuthenticationSessionMapper;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.AuthenticationSessionJpaRepository;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.AuthenticationSession;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;
import com.northgate.insurance.user.api.models.UserId;

import jakarta.persistence.EntityManager;

public class AuthenticationSessionRepositoryAdapter
                implements AuthenticationSessionRepositoryInterface {

        private final AuthenticationSessionJpaRepository repository;

        private final AuthenticationSessionMapper mapper;

        private final EntityManager entityManager;

        public AuthenticationSessionRepositoryAdapter(
                        AuthenticationSessionJpaRepository repository,
                        AuthenticationSessionMapper mapper,
                        EntityManager entityManager) {

                this.repository = Objects.requireNonNull(repository);
                this.mapper = Objects.requireNonNull(mapper);
                this.entityManager = Objects.requireNonNull(entityManager);
        }

        @Override
        @Transactional(readOnly = true)
        public Optional<AuthenticationSession> findById(
                        SessionId sessionId) {

                return repository.findById(sessionId.value())
                                .map(mapper::toDomain);
        }

        @Override
        @Transactional(propagation = Propagation.MANDATORY)
        public Optional<AuthenticationSession> findByIdForUpdate(
                        SessionId sessionId) {

                return repository.findByIdForUpdate(sessionId.value())
                                .map(mapper::toDomain);
        }

        @Override
        @Transactional(readOnly = true)
        public Optional<UserId> findUserIdBySessionId(
                        SessionId sessionId) {

                return repository
                                .findUserIdBySessionId(sessionId.value())
                                .map(userId -> UserId.of(userId.toString()));
        }

        @Override
        @Transactional(readOnly = true)
        public Optional<SessionId> findSessionIdByRefreshTokenHash(
                        RefreshTokenHash refreshTokenHash) {

                return repository
                                .findSessionIdByRefreshTokenHash(
                                                refreshTokenHash.value())
                                .map(SessionId::of);
        }

        @Override
        @Transactional(propagation = Propagation.MANDATORY)
        public List<AuthenticationSession> findActiveByUserIdForUpdate(
                        UserId userId,
                        Instant now) {

                return repository.findActiveByUserIdForUpdate(
                                userId.value(),
                                now)
                                .stream()
                                .map(mapper::toDomain)
                                .toList();
        }

        @Override
        @Transactional(readOnly = true)
        public boolean existsByRefreshTokenHash(
                        RefreshTokenHash refreshTokenHash) {

                return repository.existsByRefreshTokenHash(
                                refreshTokenHash.value());
        }

        @Override
        @Transactional(propagation = Propagation.MANDATORY)
        public void save(AuthenticationSession session) {

                Objects.requireNonNull(session);

                if (session.isNew()) {

                        if (session.getVersion() != 1) {

                                throw new IllegalStateException(
                                                "New session must have version 1");
                        }

                        entityManager.persist(
                                        mapper.toEntity(session));

                        return;
                }

                if (!session.hasChanges()) {
                        return;
                }

                var entity = repository.findById(
                                session.getId().value())
                                .orElseThrow(() -> new ConcurrentModificationException(
                                                "Authentication session no longer exists"));

                if (entity.getVersion() != session.getOriginalVersion()) {

                        throw new ConcurrentModificationException(
                                        "Authentication session was concurrently modified");
                }

                if (session.getVersion() != session.getOriginalVersion() + 1) {

                        throw new IllegalStateException(
                                        "Only one session operation per update is supported");
                }

                mapper.updateEntity(entity, session);
        }
}