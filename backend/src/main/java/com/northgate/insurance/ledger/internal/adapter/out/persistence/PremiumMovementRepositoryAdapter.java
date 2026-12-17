package com.northgate.insurance.ledger.internal.adapter.out.persistence;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.ledger.internal.adapter.out.persistence.mappers.PremiumMovementMapper;
import com.northgate.insurance.ledger.internal.adapter.out.persistence.repositories.PremiumMovementJpaRepository;
import com.northgate.insurance.ledger.internal.application.ports.PremiumMovementRepositoryInterface;
import com.northgate.insurance.ledger.internal.domain.entities.PremiumMovement;
import com.northgate.insurance.ledger.internal.domain.valueobjects.MovementId;

import jakarta.persistence.EntityManager;

public class PremiumMovementRepositoryAdapter
        implements PremiumMovementRepositoryInterface {

    private final PremiumMovementJpaRepository repository;
    private final PremiumMovementMapper mapper;
    private final EntityManager entityManager;

    public PremiumMovementRepositoryAdapter(
            PremiumMovementJpaRepository repository,
            PremiumMovementMapper mapper,
            EntityManager entityManager) {

        this.repository = Objects.requireNonNull(repository);
        this.mapper = Objects.requireNonNull(mapper);
        this.entityManager = Objects.requireNonNull(entityManager);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PremiumMovement> findById(MovementId id) {

        Objects.requireNonNull(id);

        return repository.findById(id.value())
                .map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PremiumMovement> findByPolicyId(UUID policyId) {

        Objects.requireNonNull(policyId);

        return repository
                .findAllByPolicyIdOrderByAggregateVersionAscCreatedAtAscIdAsc(
                        policyId)
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsById(MovementId id) {

        Objects.requireNonNull(id);

        return repository.existsById(id.value());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(PremiumMovement movement) {

        Objects.requireNonNull(movement);

        entityManager.persist(
                mapper.toEntity(movement));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void appendAll(List<PremiumMovement> movements) {

        Objects.requireNonNull(movements);

        List<PremiumMovement> validatedMovements = List.copyOf(movements);

        for (PremiumMovement movement : validatedMovements) {

            entityManager.persist(
                    mapper.toEntity(movement));
        }
    }
}