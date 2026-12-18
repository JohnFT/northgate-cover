package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.PolicyResponse;
import com.northgate.simple.policy.common.model.PolicyFilter;
import com.northgate.simple.shared.model.PageResult;

/** Contract of SearchPoliciesTask. */
public interface SearchPoliciesTaskInterface {

    PageResult<PolicyResponse> execute(PolicyFilter filter, int page, int size);
}
