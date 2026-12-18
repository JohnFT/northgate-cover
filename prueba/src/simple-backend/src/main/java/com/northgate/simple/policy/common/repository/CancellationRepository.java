package com.northgate.simple.policy.common.repository;

import com.northgate.simple.policy.common.entity.Cancellation;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CancellationRepository extends JpaRepository<Cancellation, UUID> {

    /** The latest cancellation of the policy, withdrawn or not. */
    Optional<Cancellation> findFirstByPolicyIdOrderByRequestedAtDesc(UUID policyId);

    /** The cancellation still in place (not withdrawn), if any. */
    default Optional<Cancellation> findOpen(UUID policyId) {
        return findFirstByPolicyIdOrderByRequestedAtDesc(policyId).filter(c -> !c.withdrawn());
    }
}
