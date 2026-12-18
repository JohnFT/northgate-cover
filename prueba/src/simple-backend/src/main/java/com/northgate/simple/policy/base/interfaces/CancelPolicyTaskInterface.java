package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.request.CancelRequest;
import com.northgate.simple.policy.base.dto.response.CommandResponse;

import java.util.UUID;

/** Schedules a cancellation and records the (negative) CANCELLATION refund movement. */
public interface CancelPolicyTaskInterface {

    CommandResponse execute(UUID policyId, CancelRequest request, UUID actor);
}
