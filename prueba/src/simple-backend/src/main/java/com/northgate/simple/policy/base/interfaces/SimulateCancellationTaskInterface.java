package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.CancellationSimulationResponse;

import java.time.LocalDate;
import java.util.UUID;

/** Refund of a cancellation: annual premium in force × R / D. Nothing is stored. */
public interface SimulateCancellationTaskInterface {

    CancellationSimulationResponse execute(UUID policyId, LocalDate effectiveDate);
}
