package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.policy.base.dto.response.PolicyDetailsResponse;
import com.northgate.simple.policy.base.interfaces.GetPolicyTaskInterface;
import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.policy.common.model.PolicyRow;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.shared.exception.ApiException;

@Component
public class GetPolicyTask implements GetPolicyTaskInterface {

    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final CancellationRepository cancellations;
    private final Clock clock;

    public GetPolicyTask(PolicyRepository policies, PolicyVersionRepository versions,
            CancellationRepository cancellations, Clock clock) {
        this.policies = policies;
        this.versions = versions;
        this.cancellations = cancellations;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyDetailsResponse execute(UUID policyId, LocalDate asOf) {
        var date = asOf == null ? LocalDate.now(clock) : asOf;
        var policy = policies.findById(policyId)
                .orElseThrow(() -> ApiException.notFound("POLICY_NOT_FOUND", "Policy " + policyId + " not found"));
        var row = PolicyRow.of(policy, policies.findListing(policyId, date).orElseThrow());
        return PolicyMarshaller.toDetails(row, versions.findByPolicyIdOrderByVersionNumber(policyId),
                cancellations.findFirstByPolicyIdOrderByRequestedAtDesc(policyId).orElse(null), date,
                clock.instant());
    }
}
