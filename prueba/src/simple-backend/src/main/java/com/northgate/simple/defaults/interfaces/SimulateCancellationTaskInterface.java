package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.CancellationSimulationResponse;
import java.time.LocalDate;
import java.util.UUID;

/** Refund of a cancellation: annual premium in force × R / D. Nothing is stored. */
public interface SimulateCancellationTaskInterface {

    CancellationSimulationResponse execute(UUID policyId, LocalDate effectiveDate);
}
