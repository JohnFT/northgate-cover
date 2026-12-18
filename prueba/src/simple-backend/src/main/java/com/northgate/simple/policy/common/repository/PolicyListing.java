package com.northgate.simple.policy.common.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Projection of the policy list query: what depends on the business date. */
public interface PolicyListing {

    UUID getId();

    String getStatus();

    BigDecimal getCurrentInsuredValue();

    BigDecimal getCurrentAnnualPremium();

    LocalDate getCancellationDate();
}
