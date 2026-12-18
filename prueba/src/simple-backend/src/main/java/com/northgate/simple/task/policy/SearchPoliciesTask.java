package com.northgate.simple.task.policy;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.PolicyFilter;
import com.northgate.simple.bean.response.PolicyResponse;
import com.northgate.simple.mapper.PolicyMapper;
import com.northgate.simple.repository.PolicyRepository;
import com.northgate.simple.repository.UserRepository;

@Component
public class SearchPoliciesTask {

    private final PolicyRepository policies;
    private final UserRepository users;
    private final Clock clock;

    public SearchPoliciesTask(PolicyRepository policies, UserRepository users, Clock clock) {
        this.policies = policies;
        this.users = users;
        this.clock = clock;
    }

    public PageResult<PolicyResponse> execute(PolicyFilter filter, int page, int size) {
        var result = policies.search(filter, page, size, LocalDate.now(clock));
        var names = users.fullNames(result.content().stream().map(r -> r.policy().issuedBy()).toList());
        return result.map(r -> PolicyMapper.toResponse(r, names));
    }
}
