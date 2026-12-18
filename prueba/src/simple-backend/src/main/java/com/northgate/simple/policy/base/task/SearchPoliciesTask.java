package com.northgate.simple.policy.base.task;

import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.policy.base.dto.response.PolicyResponse;
import com.northgate.simple.policy.base.interfaces.SearchPoliciesTaskInterface;
import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.model.PolicyFilter;
import com.northgate.simple.policy.common.model.PolicyRow;
import com.northgate.simple.policy.common.repository.PolicyListing;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.shared.model.PageResult;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;

@Component
public class SearchPoliciesTask implements SearchPoliciesTaskInterface {

    private final PolicyRepository policies;
    private final UserRepository users;
    private final Clock clock;

    public SearchPoliciesTask(PolicyRepository policies, UserRepository users, Clock clock) {
        this.policies = policies;
        this.users = users;
        this.clock = clock;
    }

    @Override
    public PageResult<PolicyResponse> execute(PolicyFilter filter, int page, int size) {
        String namePrefix = filter.businessName() == null ? null : filter.businessName().replace("%", "\\%") + "%";
        var listings = policies.searchListings(LocalDate.now(clock), filter.status(), filter.policyNumber(),
                namePrefix, PageRequest.of(page, size));
        var byId = policies.findAllById(listings.map(PolicyListing::getId).getContent()).stream()
                .collect(Collectors.toMap(Policy::id, p -> p));
        var result = PageResult.of(listings.getContent(), page, size, listings.getTotalElements())
                .map(l -> PolicyRow.of(byId.get(l.getId()), l));
        var names = users.fullNames(result.content().stream().map(r -> r.policy().issuedBy()).toList());
        return result.map(r -> PolicyMarshaller.toResponse(r, names));
    }
}
