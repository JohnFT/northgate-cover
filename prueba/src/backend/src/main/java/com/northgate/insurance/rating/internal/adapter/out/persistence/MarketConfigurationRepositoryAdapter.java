package com.northgate.insurance.rating.internal.adapter.out.persistence;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketConfigurationJpaRepository;
import com.northgate.insurance.rating.internal.adapter.out.persistence.mappers.MarketConfigurationMapper;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;

import jakarta.persistence.EntityManager;

public class MarketConfigurationRepositoryAdapter implements MarketConfigurationRepositoryInterface {

    private final MarketConfigurationJpaRepository repository;
    private final MarketConfigurationMapper mapper;
    private final EntityManager entityManager;
    private final Clock clock;

    public MarketConfigurationRepositoryAdapter(MarketConfigurationJpaRepository repository,
            MarketConfigurationMapper mapper, EntityManager entityManager, Clock clock) {
        this.repository = repository;
        this.mapper = mapper;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MarketConfiguration> findById(
            MarketConfigurationId id) {
        Objects.requireNonNull(id);
        return repository.findById(mapper.toEntityId(id))
                .map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<StoredMarketConfiguration> findAll() {
        return repository.findAllOrdered().stream()
                .map(e -> new StoredMarketConfiguration(mapper.toDomain(e), e.getCreatedBy(), e.getCreatedAt()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public int latestVersion(String marketId) {
        return repository.latestVersion(marketId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(MarketConfiguration configuration, java.util.UUID createdBy) {
        Objects.requireNonNull(configuration);

        var entity = mapper.toEntity(configuration, clock.instant(), createdBy);

        entityManager.persist(entity);
    }

}
