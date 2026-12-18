package com.northgate.simple.policy.base.interfaces;

import java.util.UUID;

import com.northgate.simple.policy.base.dto.response.WithdrawCancellationResponse;

public interface WithdrawCancellationTaskInterface {

    WithdrawCancellationResponse execute(UUID policyId, String reason, UUID actor);
}
