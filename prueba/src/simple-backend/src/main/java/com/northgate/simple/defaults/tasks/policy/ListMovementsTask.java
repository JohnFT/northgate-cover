package com.northgate.simple.defaults.tasks.policy;

import com.northgate.simple.defaults.interfaces.ListMovementsTaskInterface;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.models.PageResult;
import com.northgate.simple.defaults.beans.response.MovementResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.marshallers.MovementMarshaller;
import com.northgate.simple.defaults.repositories.MovementRepository;
import org.springframework.data.domain.PageRequest;
import com.northgate.simple.defaults.repositories.PolicyRepository;

@Component
public class ListMovementsTask implements ListMovementsTaskInterface {

    private final PolicyRepository policies;
    private final MovementRepository movements;

    public ListMovementsTask(PolicyRepository policies, MovementRepository movements) {
        this.policies = policies;
        this.movements = movements;
    }

    @Override
    public PageResult<MovementResponse> execute(UUID policyId, int page, int size) {
        if (policies.findById(policyId).isEmpty()) {
            throw ApiException.notFound("POLICY_NOT_FOUND", "Policy " + policyId + " not found");
        }
        var found = movements.findByPolicyIdOrderByCreatedAtAscIdAsc(policyId, PageRequest.of(page, size));
        return PageResult.of(found.getContent(), page, size, found.getTotalElements()).map(MovementMarshaller::toResponse);
    }
}
