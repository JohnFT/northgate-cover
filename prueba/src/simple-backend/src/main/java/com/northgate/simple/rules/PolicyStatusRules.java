package com.northgate.simple.rules;

import java.time.LocalDate;

import com.northgate.simple.bean.entity.Cancellation;
import com.northgate.simple.bean.entity.Policy;
import com.northgate.simple.bean.model.Enums.PolicyStatus;

/** Policy status for a business date, derived from the term and the open cancellation. */
public final class PolicyStatusRules {

    private PolicyStatusRules() {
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
}
