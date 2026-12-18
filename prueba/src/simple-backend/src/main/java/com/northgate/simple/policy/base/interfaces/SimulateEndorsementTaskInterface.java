package com.northgate.simple.policy.base.interfaces;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.policy.base.dto.response.EndorsementSimulationResponse;

public interface SimulateEndorsementTaskInterface {

    EndorsementSimulationResponse execute(UUID policyId, BigDecimal insuredValue, LocalDate effectiveDate);
}
