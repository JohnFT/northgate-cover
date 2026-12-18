package com.northgate.insurance.ledger.internal.adapter.out.persistence.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.ledger.internal.adapter.out.persistence.entities.PremiumMovementEntity;

public interface PremiumMovementJpaRepository
        extends Repository<PremiumMovementEntity, UUID> {

    Optional<PremiumMovementEntity> findById(UUID id);

    boolean existsById(UUID id);

    List<PremiumMovementEntity> findAllByPolicyIdOrderByAggregateVersionAscCreatedAtAscIdAsc(
            UUID policyId);
}