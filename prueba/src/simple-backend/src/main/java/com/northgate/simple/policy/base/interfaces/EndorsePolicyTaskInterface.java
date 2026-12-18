package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.request.EndorseRequest;
import com.northgate.simple.policy.base.dto.response.CommandResponse;

import java.util.UUID;

/** Adds a policy version with the new insured value and records the prorated ENDORSEMENT movement. */
public interface EndorsePolicyTaskInterface {

    CommandResponse execute(UUID policyId, EndorseRequest request, UUID actor);
}
