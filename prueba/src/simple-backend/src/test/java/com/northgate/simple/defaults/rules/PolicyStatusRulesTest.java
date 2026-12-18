package com.northgate.simple.defaults.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.northgate.simple.defaults.models.entity.Cancellation;
import com.northgate.simple.defaults.models.entity.Policy;
import com.northgate.simple.defaults.models.Enums.PolicyStatus;

class PolicyStatusRulesTest {

    static final LocalDate START = LocalDate.of(2027, 1, 1);
    static final Policy POLICY = new Policy(UUID.randomUUID(), "POL-2026-000001", UUID.randomUUID(), "Shop",
            "OFFICE", "EUR", "EXERCISE_EUR", 1, START, ProrationRules.termEnd(START), Instant.now(), null, "r",
            "SIMPLE");

    static Cancellation cancellationOn(LocalDate date) {
        return new Cancellation(UUID.randomUUID(), POLICY.id(), date, "r", Instant.now(), null, null, null, null);
    }

    @Test
    void followsTheTermAndTheScheduledCancellation() {
        assertThat(PolicyStatusRules.status(POLICY, null, START.minusDays(1))).isEqualTo(PolicyStatus.PENDING);
        assertThat(PolicyStatusRules.status(POLICY, null, START)).isEqualTo(PolicyStatus.ACTIVE);
        assertThat(PolicyStatusRules.status(POLICY, null, START.plusYears(1))).isEqualTo(PolicyStatus.EXPIRED);

        var cancellation = cancellationOn(START.plusMonths(6));
        assertThat(PolicyStatusRules.status(POLICY, cancellation, START.plusMonths(1)))
                .isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED);
        assertThat(PolicyStatusRules.status(POLICY, cancellation, START.plusMonths(6)))
                .isEqualTo(PolicyStatus.CANCELLED);
    }
}
