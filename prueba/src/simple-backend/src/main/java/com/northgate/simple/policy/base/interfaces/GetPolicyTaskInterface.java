package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.PolicyDetailResponse;
import com.northgate.simple.policy.base.dto.response.PolicyResponse;

import java.util.UUID;

/** Contract of GetPolicyTask. */
public interface GetPolicyTaskInterface {

    PolicyDetailResponse execute(UUID policyId);

    PolicyResponse summary(UUID policyId);
}
