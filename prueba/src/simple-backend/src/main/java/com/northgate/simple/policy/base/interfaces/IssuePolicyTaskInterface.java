package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.CommandResponse;

import java.util.UUID;

/** Turns an open, issuable quote into an annual policy with version 1 and its ISSUE movement. */
public interface IssuePolicyTaskInterface {

    CommandResponse execute(UUID quoteId, String reason, UUID actor);
}
