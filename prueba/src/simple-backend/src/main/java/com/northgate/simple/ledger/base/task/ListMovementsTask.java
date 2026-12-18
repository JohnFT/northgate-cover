package com.northgate.simple.ledger.base.task;

import com.northgate.simple.ledger.base.dto.response.MovementResponse;
import com.northgate.simple.ledger.base.interfaces.ListMovementsTaskInterface;
import com.northgate.simple.ledger.base.marshaller.MovementMarshaller;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.shared.model.PageResult;

import java.util.UUID;

import org.springframework.stereotype.Component;

import org.springframework.data.domain.PageRequest;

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
        var found = movements.findByPolicyIdOrderByEffectiveDateAscCreatedAtAscAggregateVersionAscIdAsc(policyId, PageRequest.of(page, size));
        return PageResult.of(found.getContent(), page, size, found.getTotalElements()).map(MovementMarshaller::toResponse);
    }
}
