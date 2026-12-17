package com.northgate.insurance.policy.internal.adapter.out.persistence.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.CancellationRequestEntity;

public interface CancellationRequestJpaRepository
        extends Repository<CancellationRequestEntity, UUID> {

    Optional<CancellationRequestEntity> findById(UUID id);

    boolean existsById(UUID id);

    List<CancellationRequestEntity> findAllByPolicyIdOrderByRequestedAtAscIdAsc(
            UUID policyId);
}