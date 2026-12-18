package com.northgate.simple.ledger.common.repository;

import com.northgate.simple.ledger.common.entity.Movement;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Premium ledger: insert and read only (the entity is @Immutable). */
public interface MovementRepository extends JpaRepository<Movement, UUID> {

    Page<Movement> findByPolicyIdOrderByEffectiveDateAscCreatedAtAscAggregateVersionAscIdAsc(UUID policyId, Pageable pageable);

    Optional<Movement> findFirstByPolicyIdAndPolicyVersionNumberAndType(UUID policyId, Integer number, String type);

    Optional<Movement> findFirstByCancellationIdAndType(UUID cancellationId, String type);
}
