package com.northgate.simple.defaults.tasks.policy;

import com.northgate.simple.defaults.interfaces.GetPolicyTaskInterface;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.models.entity.Cancellation;
import com.northgate.simple.defaults.models.PolicyRow;
import com.northgate.simple.defaults.beans.response.PolicyDetailResponse;
import com.northgate.simple.defaults.beans.response.PolicyResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.marshallers.PolicyMarshaller;
import com.northgate.simple.defaults.repositories.CancellationRepository;
import com.northgate.simple.defaults.repositories.PolicyRepository;
import com.northgate.simple.defaults.repositories.PolicyVersionRepository;
import com.northgate.simple.defaults.repositories.UserRepository;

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
