package com.northgate.simple.bean.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.northgate.simple.bean.entity.Policy;

/** A policy as listed: the row plus its status and version in force on the query date. */
public record PolicyRow(Policy policy, String status, BigDecimal insuredValue, BigDecimal annualPremium,
        LocalDate scheduledCancellationDate) {
}
