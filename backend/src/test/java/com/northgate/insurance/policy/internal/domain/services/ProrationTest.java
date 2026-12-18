package com.northgate.insurance.policy.internal.domain.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import org.junit.jupiter.api.Test;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyTerm;
import com.northgate.insurance.shared.Money;

class ProrationTest {
    private final PolicyTerm term = PolicyTerm.create(LocalDate.parse("2023-03-01"));
    private final ProrationService service = new ProrationService();
    private final Money premium = new Money(BigDecimal.valueOf(340), Currency.getInstance("EUR"));

    @Test
    void leapYearTerm() {
        assertEquals(LocalDate.parse("2024-02-29"), term.endDate());
        assertEquals(366, term.totalDays());
    }

    @Test
    void halfTermEndorsement() {
        var date = LocalDate.parse("2023-08-31");
        assertEquals(183, term.remainingDays(date));
        var next = new Money(BigDecimal.valueOf(510), premium.currency());
        assertEquals(new BigDecimal("85.00"), service.calculateEndorsement(premium, next, term, date).amount());
    }

    @Test
    void cancellationIncludesEffectiveDate() {
        var date = LocalDate.parse("2023-09-01");
        assertEquals(182, term.remainingDays(date));
        assertEquals(new BigDecimal("-169.07"), service.calculateCancellation(premium, term, date).amount());
    }
}
