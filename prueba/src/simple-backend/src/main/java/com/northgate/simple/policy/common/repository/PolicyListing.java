package com.northgate.simple.policy.common.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One row of PolicyRepository.LISTING. */
public interface PolicyListing {

    UUID getId();

    String getStatus();

    Integer getCurrentVersionNumber();

    BigDecimal getCurrentInsuredValue();

    BigDecimal getCurrentAnnualPremium();

    Integer getLatestVersionNumber();

    BigDecimal getNetPremium();

    LocalDate getCancellationDate();
}
