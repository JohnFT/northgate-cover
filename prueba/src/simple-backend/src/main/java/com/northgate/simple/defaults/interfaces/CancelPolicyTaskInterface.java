package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.request.CancelRequest;
import com.northgate.simple.defaults.beans.response.CommandResponse;
import java.util.UUID;

/** Schedules a cancellation and records the (negative) CANCELLATION refund movement. */
public interface CancelPolicyTaskInterface {

    CommandResponse execute(UUID policyId, CancelRequest request, UUID actor);
}
