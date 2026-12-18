package com.northgate.insurance.policy.internal.adapter.out.persistence.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyVersionEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyVersionEntityId;

public interface PolicyVersionJpaRepository
        extends Repository<PolicyVersionEntity, PolicyVersionEntityId> {

    Optional<PolicyVersionEntity> findById(
            PolicyVersionEntityId id);

    boolean existsById(
            PolicyVersionEntityId id);

    List<PolicyVersionEntity> findAllByIdPolicyIdOrderByIdVersionNumberAsc(
            UUID policyId);
}