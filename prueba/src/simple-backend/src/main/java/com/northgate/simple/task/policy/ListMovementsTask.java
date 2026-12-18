package com.northgate.simple.task.policy;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.response.MovementResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.MovementMapper;
import com.northgate.simple.repository.MovementRepository;
import org.springframework.data.domain.PageRequest;
import com.northgate.simple.repository.PolicyRepository;

@Component
public class ListMovementsTask {

    private final PolicyRepository policies;
    private final MovementRepository movements;

    public ListMovementsTask(PolicyRepository policies, MovementRepository movements) {
        this.policies = policies;
        this.movements = movements;
    }

    public PageResult<MovementResponse> execute(UUID policyId, int page, int size) {
        if (policies.findById(policyId).isEmpty()) {
            throw ApiException.notFound("POLICY_NOT_FOUND", "Policy " + policyId + " not found");
        }
        var found = movements.findByPolicyIdOrderByCreatedAtAscIdAsc(policyId, PageRequest.of(page, size));
        return PageResult.of(found.getContent(), page, size, found.getTotalElements()).map(MovementMapper::toResponse);
    }
}
