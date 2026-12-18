package com.northgate.simple.policy.base.interfaces;

import java.util.UUID;

import com.northgate.simple.policy.base.dto.response.WithdrawEndorsementResponse;

public interface WithdrawEndorsementTaskInterface {

    WithdrawEndorsementResponse execute(UUID policyId, long number, UUID key, String reason, UUID actor);
}
