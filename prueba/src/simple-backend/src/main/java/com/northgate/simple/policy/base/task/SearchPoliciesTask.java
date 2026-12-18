package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.policy.base.dto.response.PolicySummaryResponse;
import com.northgate.simple.policy.base.interfaces.SearchPoliciesTaskInterface;
import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.model.PolicyFilter;
import com.northgate.simple.policy.common.model.PolicyRow;
import com.northgate.simple.policy.common.repository.PolicyListing;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.shared.model.PageResult;

@Component
public class SearchPoliciesTask implements SearchPoliciesTaskInterface {

    private final PolicyRepository policies;
    private final Clock clock;

    public SearchPoliciesTask(PolicyRepository policies, Clock clock) {
        this.policies = policies;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<PolicySummaryResponse> execute(PolicyFilter filter, int page, int size) {
        LocalDate asOf = filter.asOf() == null ? LocalDate.now(clock) : filter.asOf();
        String namePrefix = filter.businessName() == null ? null : filter.businessName().replace("%", "\\%") + "%";
        var listings = policies.searchListings(asOf, filter.status(), filter.policyNumber(), namePrefix,
                filter.businessType(), filter.quoteId() == null ? null : filter.quoteId().toString(),
                PageRequest.of(page, size));
        var byId = policies.findAllById(listings.map(PolicyListing::getId).getContent()).stream()
                .collect(Collectors.toMap(Policy::id, p -> p));
        var now = clock.instant();
        return PageResult.of(listings.getContent(), page, size, listings.getTotalElements())
                .map(l -> PolicyMarshaller.toSummary(PolicyRow.of(byId.get(l.getId()), l), asOf, now));
    }
}
