package com.northgate.simple.policy.common.service;

import com.northgate.simple.shared.constants.Enums.PolicyStatus;

import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PolicyStatusServiceTest {

    static final LocalDate START = LocalDate.of(2027, 1, 1);
    static final Policy POLICY = new Policy(UUID.randomUUID(), "POL-2026-000001", UUID.randomUUID(), "Shop",
            "OFFICE", "EUR", "EXERCISE_EUR", 1, START, ProrationService.termEnd(START), Instant.now(), null, "r",
            "SIMPLE");

    static Cancellation cancellationOn(LocalDate date) {
        return new Cancellation(UUID.randomUUID(), POLICY.id(), date, "r", Instant.now(), null, null, null, null);
    }

    @Test
    void followsTheTermAndTheScheduledCancellation() {
        assertThat(PolicyStatusService.status(POLICY, null, START.minusDays(1))).isEqualTo(PolicyStatus.PENDING);
        assertThat(PolicyStatusService.status(POLICY, null, START)).isEqualTo(PolicyStatus.ACTIVE);
        assertThat(PolicyStatusService.status(POLICY, null, START.plusYears(1))).isEqualTo(PolicyStatus.EXPIRED);

        var cancellation = cancellationOn(START.plusMonths(6));
        assertThat(PolicyStatusService.status(POLICY, cancellation, START.plusMonths(1)))
                .isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED);
        assertThat(PolicyStatusService.status(POLICY, cancellation, START.plusMonths(6)))
                .isEqualTo(PolicyStatus.CANCELLED);
    }
}
