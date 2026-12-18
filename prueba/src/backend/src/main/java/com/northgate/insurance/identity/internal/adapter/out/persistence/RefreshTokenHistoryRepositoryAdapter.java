package com.northgate.insurance.identity.internal.adapter.out.persistence;

import java.util.Objects;
import java.util.Optional;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.RefreshTokenHistoryMapper;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.RefreshTokenHistoryJpaRepository;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHistoryRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.ConsumedRefreshToken;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

import jakarta.persistence.EntityManager;

public class RefreshTokenHistoryRepositoryAdapter
        implements RefreshTokenHistoryRepositoryInterface {

    private final RefreshTokenHistoryJpaRepository repository;

    private final RefreshTokenHistoryMapper mapper;

    private final EntityManager entityManager;

    public RefreshTokenHistoryRepositoryAdapter(
            RefreshTokenHistoryJpaRepository repository,
            RefreshTokenHistoryMapper mapper,
            EntityManager entityManager) {

        this.repository = Objects.requireNonNull(repository);
        this.mapper = Objects.requireNonNull(mapper);
        this.entityManager = Objects.requireNonNull(entityManager);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConsumedRefreshToken> findByTokenHash(
            RefreshTokenHash tokenHash) {

        return repository.findById(tokenHash.value())
                .map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByTokenHash(
            RefreshTokenHash tokenHash) {

        return repository.existsById(tokenHash.value());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(
            ConsumedRefreshToken consumedRefreshToken) {

        Objects.requireNonNull(consumedRefreshToken);

        var entity = mapper.toEntity(consumedRefreshToken);

        entityManager.persist(entity);
    }
}