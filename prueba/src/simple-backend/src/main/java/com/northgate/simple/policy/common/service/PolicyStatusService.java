package com.northgate.simple.policy.common.service;

import com.northgate.simple.shared.constants.Enums.PolicyStatus;

import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;

import java.time.LocalDate;

/** Policy status for a business date, derived from the term and the open cancellation. */
public final class PolicyStatusService {

    private PolicyStatusService() {
    }

    /** @param cancellation the latest cancellation that was not withdrawn, or null */
    public static PolicyStatus status(Policy policy, Cancellation cancellation, LocalDate today) {
        if (today.isBefore(policy.startDate())) {
            return PolicyStatus.PENDING;
        }
        if (cancellation != null && !today.isBefore(cancellation.effectiveDate())) {
            return PolicyStatus.CANCELLED;
        }
        if (today.isAfter(policy.endDate())) {
            return PolicyStatus.EXPIRED;
        }
        if (cancellation != null) {
            return PolicyStatus.CANCELLATION_SCHEDULED;
        }
        return PolicyStatus.ACTIVE;
    }

    /** SCHEDULED, EFFECTIVE or WITHDRAWN on the given date. */
    public static String cancellationStatus(Cancellation cancellation, LocalDate date) {
        if (cancellation.withdrawn()) {
            return "WITHDRAWN";
        }
        return date.isBefore(cancellation.effectiveDate()) ? "SCHEDULED" : "EFFECTIVE";
    }
}
