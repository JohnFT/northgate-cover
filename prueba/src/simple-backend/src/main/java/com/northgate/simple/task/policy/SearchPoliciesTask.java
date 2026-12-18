package com.northgate.simple.task.policy;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.PolicyFilter;
import com.northgate.simple.bean.response.PolicyResponse;
import com.northgate.simple.mapper.PolicyMapper;
import com.northgate.simple.repository.PolicyListing;
import com.northgate.simple.repository.PolicyRepository;
import com.northgate.simple.bean.entity.Policy;
import com.northgate.simple.bean.model.PolicyRow;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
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
        String namePrefix = filter.businessName() == null ? null : filter.businessName().replace("%", "\\%") + "%";
        var listings = policies.searchListings(LocalDate.now(clock), filter.status(), filter.policyNumber(),
                namePrefix, PageRequest.of(page, size));
        var byId = policies.findAllById(listings.map(PolicyListing::getId).getContent()).stream()
                .collect(Collectors.toMap(Policy::id, p -> p));
        var result = PageResult.of(listings.getContent(), page, size, listings.getTotalElements())
                .map(l -> PolicyRow.of(byId.get(l.getId()), l));
        var names = users.fullNames(result.content().stream().map(r -> r.policy().issuedBy()).toList());
        return result.map(r -> PolicyMapper.toResponse(r, names));
    }
}
