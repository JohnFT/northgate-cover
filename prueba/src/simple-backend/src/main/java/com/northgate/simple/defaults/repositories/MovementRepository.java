package com.northgate.simple.defaults.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.simple.defaults.models.entity.Movement;

/** Premium ledger: insert and read only (the entity is @Immutable). */
public interface MovementRepository extends JpaRepository<Movement, UUID> {

    Page<Movement> findByPolicyIdOrderByCreatedAtAscIdAsc(UUID policyId, Pageable pageable);

    Optional<Movement> findFirstByCancellationIdAndType(UUID cancellationId, String type);
}
