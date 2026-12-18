package com.northgate.simple.policy.common.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.repository.PolicyListing;

/** A policy with its listing values on a date. */
public record PolicyRow(Policy policy, String status, Integer currentVersionNumber, BigDecimal insuredValue,
        BigDecimal annualPremium, Integer latestVersionNumber, BigDecimal netPremium,
        LocalDate scheduledCancellationDate) {

    public static PolicyRow of(Policy policy, PolicyListing listing) {
        return new PolicyRow(policy, listing.getStatus(), listing.getCurrentVersionNumber(),
                listing.getCurrentInsuredValue(), listing.getCurrentAnnualPremium(), listing.getLatestVersionNumber(),
                listing.getNetPremium(), listing.getCancellationDate());
    }
}
