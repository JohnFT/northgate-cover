package com.northgate.simple.policy.base.interfaces;

import java.util.UUID;

import com.northgate.simple.policy.base.dto.response.IssuePolicyResponse;

/** Turns an open, reviewed quote into a policy. */
public interface IssuePolicyTaskInterface {

    IssuePolicyResponse execute(UUID quoteId, String reason, UUID actor);
}
