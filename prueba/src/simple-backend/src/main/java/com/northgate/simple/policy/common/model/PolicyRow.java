package com.northgate.simple.policy.common.model;

import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.repository.PolicyListing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A policy as listed: the row plus its status and version in force on the query date. */
public record PolicyRow(Policy policy, String status, BigDecimal insuredValue, BigDecimal annualPremium,
        LocalDate scheduledCancellationDate) {

    public static PolicyRow of(Policy policy, PolicyListing listing) {
        return new PolicyRow(policy, listing.getStatus(), listing.getCurrentInsuredValue(),
                listing.getCurrentAnnualPremium(), listing.getCancellationDate());
    }
}
