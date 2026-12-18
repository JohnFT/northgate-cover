package com.northgate.simple.policy.base.task;

import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.policy.base.dto.response.PolicyDetailResponse;
import com.northgate.simple.policy.base.dto.response.PolicyResponse;
import com.northgate.simple.policy.base.interfaces.GetPolicyTaskInterface;
import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.model.PolicyRow;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.shared.exception.ApiException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Component;

@Component
public class GetPolicyTask implements GetPolicyTaskInterface {

    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final CancellationRepository cancellations;
    private final UserRepository users;
    private final Clock clock;

    public GetPolicyTask(PolicyRepository policies, PolicyVersionRepository versions,
            CancellationRepository cancellations, UserRepository users, Clock clock) {
        this.policies = policies;
        this.versions = versions;
        this.cancellations = cancellations;
        this.users = users;
        this.clock = clock;
    }

    @Override
    public PolicyDetailResponse execute(UUID policyId) {
        var today = LocalDate.now(clock);
        var row = find(policyId, today);
        var latest = cancellations.findFirstByPolicyIdOrderByRequestedAtDesc(policyId).orElse(null);
        return PolicyMarshaller.toDetail(row, versions.findByPolicyIdOrderByVersionNumber(policyId), latest, cancellationStatus(latest, today),
                users.fullNames(Arrays.asList(row.policy().issuedBy())));
    }

    @Override
    public PolicyResponse summary(UUID policyId) {
        var row = find(policyId, LocalDate.now(clock));
        return PolicyMarshaller.toResponse(row, users.fullNames(Arrays.asList(row.policy().issuedBy())));
    }

    private PolicyRow find(UUID policyId, LocalDate today) {
        var policy = policies.findById(policyId)
                .orElseThrow(() -> ApiException.notFound("POLICY_NOT_FOUND", "Policy " + policyId + " not found"));
        return PolicyRow.of(policy, policies.findListing(policyId, today).orElseThrow());
    }

    private static String cancellationStatus(Cancellation cancellation, LocalDate today) {
        if (cancellation == null) {
            return null;
        }
        if (cancellation.withdrawn()) {
            return "WITHDRAWN";
        }
        return today.isBefore(cancellation.effectiveDate()) ? "SCHEDULED" : "EFFECTIVE";
    }
}
