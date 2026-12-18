package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.PolicyResponse;
import com.northgate.simple.defaults.models.PageResult;
import com.northgate.simple.defaults.models.PolicyFilter;

/** Contract of SearchPoliciesTask. */
public interface SearchPoliciesTaskInterface {

    PageResult<PolicyResponse> execute(PolicyFilter filter, int page, int size);
}
