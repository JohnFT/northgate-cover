package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.CommandResponse;

import java.util.UUID;

/**
 * Withdraws a scheduled cancellation before its effective date and reverses its
 * refund with a compensating CANCELLATION_REVERSAL movement.
 */
public interface WithdrawCancellationTaskInterface {

    CommandResponse execute(UUID policyId, String reason, UUID actor);
}
