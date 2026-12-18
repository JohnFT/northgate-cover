package com.northgate.simple.policy.base.interfaces;

import java.util.UUID;

import com.northgate.simple.policy.base.dto.request.CancelPolicyRequest;
import com.northgate.simple.policy.base.dto.response.CancelPolicyResponse;

public interface CancelPolicyTaskInterface {

    CancelPolicyResponse execute(UUID policyId, CancelPolicyRequest request, UUID actor);
}
