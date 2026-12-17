package com.northgate.insurance.policy.internal.application.ports;

import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;

public interface PolicyRepositoryInterface {

    Optional<Policy> findById(PolicyId id);

    Optional<Policy> findByPolicyNumber(
            PolicyNumber policyNumber);

    Optional<Policy> findByQuoteId(UUID quoteId);

    boolean existsById(PolicyId id);

    boolean existsByPolicyNumber(
            PolicyNumber policyNumber);

    boolean existsByQuoteId(UUID quoteId);

    void save(Policy policy);
}