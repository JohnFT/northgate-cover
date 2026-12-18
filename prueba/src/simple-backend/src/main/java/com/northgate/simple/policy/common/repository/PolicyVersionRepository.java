package com.northgate.simple.policy.common.repository;

import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.entity.PolicyVersionId;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, PolicyVersionId> {

    /** Oldest first. */
    List<PolicyVersion> findByPolicyIdOrderByVersionNumber(UUID policyId);
}
