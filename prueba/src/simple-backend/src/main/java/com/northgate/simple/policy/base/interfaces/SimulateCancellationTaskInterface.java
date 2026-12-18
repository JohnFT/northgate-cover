package com.northgate.simple.policy.base.interfaces;

import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.policy.base.dto.response.CancellationSimulationResponse;

public interface SimulateCancellationTaskInterface {

    CancellationSimulationResponse execute(UUID policyId, LocalDate effectiveDate);
}
