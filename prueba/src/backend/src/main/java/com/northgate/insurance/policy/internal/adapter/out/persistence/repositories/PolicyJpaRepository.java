package com.northgate.insurance.policy.internal.adapter.out.persistence.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyEntity;

public interface PolicyJpaRepository
        extends Repository<PolicyEntity, UUID> {

    Optional<PolicyEntity> findById(UUID id);

    Optional<PolicyEntity> findByPolicyNumber(
            String policyNumber);

    Optional<PolicyEntity> findByQuoteId(UUID quoteId);

    boolean existsById(UUID id);

    boolean existsByPolicyNumber(String policyNumber);

    boolean existsByQuoteId(UUID quoteId);
}