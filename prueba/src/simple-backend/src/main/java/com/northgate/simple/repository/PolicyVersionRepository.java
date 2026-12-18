package com.northgate.simple.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.simple.bean.entity.PolicyVersion;
import com.northgate.simple.bean.entity.PolicyVersionId;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, PolicyVersionId> {

    /** Oldest first. */
    List<PolicyVersion> findByPolicyIdOrderByVersionNumber(UUID policyId);
}
