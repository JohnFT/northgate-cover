package com.northgate.simple.policy.base.task;

import com.northgate.simple.shared.constants.Enums.PolicyStatus;

import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.policy.common.service.PolicyStatusService;
import com.northgate.simple.policy.common.service.ProrationService;
import com.northgate.simple.shared.exception.ApiException;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

/** Loads what the policy tasks need and answers the shared questions about it. */
@Component
public class PolicyContext {

    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final CancellationRepository cancellations;

    public PolicyContext(PolicyRepository policies, PolicyVersionRepository versions,
            CancellationRepository cancellations) {
        this.policies = policies;
        this.versions = versions;
        this.cancellations = cancellations;
    }

    public Loaded load(UUID policyId, LocalDate today) {
        var policy = policies.findById(policyId)
                .orElseThrow(() -> ApiException.notFound("POLICY_NOT_FOUND", "Policy " + policyId + " not found"));
        return new Loaded(policy, versions.findByPolicyIdOrderByVersionNumber(policyId), cancellations.findOpen(policyId).orElse(null),
                today);
    }

    /** A policy with its versions (oldest first) and the cancellation still in place, on a business date. */
    public record Loaded(Policy policy, List<PolicyVersion> versions, Cancellation openCancellation,
            LocalDate today) {

        public PolicyStatus status() {
            return PolicyStatusService.status(policy, openCancellation, today);
        }

        /** The version in force on the date: the highest version already effective. */
        public PolicyVersion versionAt(LocalDate date) {
            return versions.stream()
                    .filter(v -> v.withdrawnAt() == null && !v.effectiveDate().isAfter(date))
                    .max(Comparator.comparingInt(PolicyVersion::versionNumber))
                    .orElse(versions.getFirst());
        }

        public PolicyVersion latestVersion() {
            return versions.getLast();
        }

        /** The highest version not withdrawn (withdrawn endorsements never take effect). */
        public PolicyVersion latestStandingVersion() {
            return versions.reversed().stream().filter(v -> v.withdrawnAt() == null).findFirst().orElseThrow();
        }

        public long termDays() {
            return ProrationService.termDays(policy.startDate(), policy.endDate());
        }

        public long remainingDays(LocalDate effectiveDate) {
            return ProrationService.remainingDays(effectiveDate, policy.endDate());
        }

        /** Endorsements and cancellations need an active policy and a date from today to the term end. */
        public void requireChangeable(LocalDate effectiveDate, String operation) {
            if (openCancellation != null) {
                throw ApiException.conflict("CANCELLATION_ALREADY_SCHEDULED",
                        "Policy already has a scheduled cancellation");
            }
            if ("Endorsement".equals(operation)) {
                versions.stream().filter(v -> v.versionNumber() > 1 && v.withdrawnAt() == null && v.effectiveDate().isAfter(today))
                        .max(Comparator.comparingInt(PolicyVersion::versionNumber)).ifPresent(v -> {
                            throw new ApiException(409, "ENDORSEMENT_ALREADY_SCHEDULED", "An endorsement is pending",
                                    java.util.Map.of("versionNumber", v.versionNumber(), "effectiveDate", v.effectiveDate()));
                        });
            }
            if (status() != PolicyStatus.ACTIVE) {
                throw ApiException.conflict("POLICY_NOT_ACTIVE", "Only active policies can be changed");
            }
            if (effectiveDate.isBefore(today)) {
                throw ApiException.invalid("INVALID_EFFECTIVE_DATE", operation + " effective date cannot be in the past");
            }
            if (effectiveDate.isBefore(policy.startDate()) || effectiveDate.isAfter(policy.endDate())) {
                throw ApiException.invalid("INVALID_EFFECTIVE_DATE",
                        operation + " effective date must be within the policy term");
            }
        }
    }
}
