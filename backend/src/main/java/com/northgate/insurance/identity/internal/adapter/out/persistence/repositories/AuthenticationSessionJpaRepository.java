package com.northgate.insurance.identity.internal.adapter.out.persistence.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.northgate.insurance.identity.internal.adapter.out.persistence.entities.AuthenticationSessionEntity;

import jakarta.persistence.LockModeType;

public interface AuthenticationSessionJpaRepository
        extends Repository<AuthenticationSessionEntity, UUID> {

    Optional<AuthenticationSessionEntity> findById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT session
            FROM AuthenticationSessionEntity session
            WHERE session.id = :sessionId
            """)
    Optional<AuthenticationSessionEntity> findByIdForUpdate(
            @Param("sessionId") UUID sessionId);

    @Query("""
            SELECT session.userId
            FROM AuthenticationSessionEntity session
            WHERE session.id = :sessionId
            """)
    Optional<UUID> findUserIdBySessionId(
            @Param("sessionId") UUID sessionId);

    @Query("""
            SELECT session.id
            FROM AuthenticationSessionEntity session
            WHERE session.refreshTokenHash = :tokenHash
            """)
    Optional<UUID> findSessionIdByRefreshTokenHash(
            @Param("tokenHash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT session
            FROM AuthenticationSessionEntity session
            WHERE session.userId = :userId
                AND session.revokedAt IS NULL
                AND session.createdAt <= :now
                AND session.expiresAt > :now
                AND session.refreshTokenExpiresAt > :now
            ORDER BY session.id
            """)
    List<AuthenticationSessionEntity> findActiveByUserIdForUpdate(
            @Param("userId") UUID userId,
            @Param("now") Instant now);

    boolean existsByRefreshTokenHash(String refreshTokenHash);
}