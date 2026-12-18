package com.northgate.simple.policy.common.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Proration over actual days (leap years included). D = days of the term and
 * R = days from the effective date to the end, both ends inclusive.
 */
public final class ProrationService {

    private ProrationService() {
    }

    public static LocalDate termEnd(LocalDate start) {
        return start.plusYears(1).minusDays(1);
    }

    public static long termDays(LocalDate start, LocalDate end) {
        return ChronoUnit.DAYS.between(start, end) + 1;
    }

    public static long remainingDays(LocalDate effectiveDate, LocalDate end) {
        return ChronoUnit.DAYS.between(effectiveDate, end) + 1;
    }

    /** amount × R / D, rounded HALF_UP to 2 decimals. */
    public static BigDecimal prorate(BigDecimal amount, long remainingDays, long termDays) {
        return amount.multiply(BigDecimal.valueOf(remainingDays))
                .divide(BigDecimal.valueOf(termDays), 2, RoundingMode.HALF_UP);
    }
}
