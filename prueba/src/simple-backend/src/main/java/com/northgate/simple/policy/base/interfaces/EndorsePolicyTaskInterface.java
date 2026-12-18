package com.northgate.simple.policy.base.interfaces;

import java.util.UUID;

import com.northgate.simple.policy.base.dto.request.EndorsePolicyRequest;
import com.northgate.simple.policy.base.dto.response.EndorsePolicyResponse;

public interface EndorsePolicyTaskInterface {

    EndorsePolicyResponse execute(UUID policyId, EndorsePolicyRequest request, UUID actor);
}
