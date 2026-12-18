package com.northgate.insurance.identity.internal.application.services;

import java.time.Instant;
import java.util.Objects;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.models.GeneratedRefreshToken;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenGeneratorInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHashRegistryInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHasherInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHistoryRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Generates refresh tokens whose SHA-256 hash has never been issued before.
 *
 * <p>
 * Tokens come from {@link java.security.SecureRandom} with at least 256 bits
 * of entropy, so a collision is not expected in practice; the bounded retry
 * loop only guarantees termination. Only the hash is persisted.
 *
 * <p>
 * Uniqueness is guaranteed by reserving the hash in the write-once hash
 * registry inside the caller's transaction. The lookups against current and
 * consumed tokens are fast, non-authoritative pre-checks: on their own they
 * cannot rule out a concurrent transaction issuing the same hash, while the
 * registry's primary key can. If the caller's transaction rolls back, the
 * reservation is released with it.
 */
public class RefreshTokenGenerationService {

    static final int MAX_ATTEMPTS = 5;

    private final RefreshTokenGeneratorInterface generator;
    private final RefreshTokenHasherInterface hasher;
    private final AuthenticationSessionRepositoryInterface sessionRepository;
    private final RefreshTokenHistoryRepositoryInterface historyRepository;
    private final RefreshTokenHashRegistryInterface hashRegistry;

    public RefreshTokenGenerationService(
            RefreshTokenGeneratorInterface generator,
            RefreshTokenHasherInterface hasher,
            AuthenticationSessionRepositoryInterface sessionRepository,
            RefreshTokenHistoryRepositoryInterface historyRepository,
            RefreshTokenHashRegistryInterface hashRegistry) {

        this.generator = Objects.requireNonNull(generator);
        this.hasher = Objects.requireNonNull(hasher);
        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.historyRepository = Objects.requireNonNull(historyRepository);
        this.hashRegistry = Objects.requireNonNull(hashRegistry);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public GeneratedRefreshToken generate(Instant now) {

        Objects.requireNonNull(now, "Generation time is required");

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            var token = generator.generate();

            var hash = hasher.hash(token);

            if (sessionRepository.existsByRefreshTokenHash(hash)
                    || historyRepository.existsByTokenHash(hash)) {
                continue;
            }

            if (hashRegistry.reserve(hash, now)) {
                return new GeneratedRefreshToken(token, hash);
            }
        }

        throw new BusinessException(
                ErrorCode.REFRESH_TOKEN_GENERATION_FAILED,
                "Unable to generate a unique refresh token");
    }
}
