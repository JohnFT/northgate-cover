package com.northgate.simple.policy.base.interfaces;

import com.northgate.simple.policy.base.dto.response.EndorsementSimulationResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Prices a new insured value with the policy's own market version and prorates
 * the annual difference: (new − current) × R / D. Nothing is stored.
 */
public interface SimulateEndorsementTaskInterface {

    EndorsementSimulationResponse execute(UUID policyId, BigDecimal insuredValue, LocalDate effectiveDate);
}
