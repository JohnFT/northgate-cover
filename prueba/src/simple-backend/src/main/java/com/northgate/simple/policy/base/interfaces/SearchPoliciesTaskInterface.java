package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.PolicySummaryResponse;
import com.northgate.simple.policy.common.model.PolicyFilter;
import com.northgate.simple.shared.model.PageResult;

public interface SearchPoliciesTaskInterface {

    PageResult<PolicySummaryResponse> execute(PolicyFilter filter, int page, int size);
}
