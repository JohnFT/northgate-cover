package com.northgate.simple.policy.base.interfaces;

import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.policy.base.dto.response.PolicyDetailsResponse;

/** The policy evaluated on asOf (null = today). */
public interface GetPolicyTaskInterface {

    PolicyDetailsResponse execute(UUID policyId, LocalDate asOf);
}
