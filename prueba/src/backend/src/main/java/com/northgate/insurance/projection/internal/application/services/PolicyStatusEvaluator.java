package com.northgate.insurance.projection.internal.application.services;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellation;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellationStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummary;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;

/**
 * Date-dependent policy evaluation for the read model. The rules mirror the
 * Policy aggregate (they are duplicated, not shared, because the projection
 * must not depend on Policy internals); ADR 0003 lists them and
 * {@code PolicyStatusEvaluatorTest} pins them.
 *
 * <ul>
 * <li>Status precedence: PENDING (before start), CANCELLED (outstanding
 * cancellation effective on or before the date, even after the term end),
 * EXPIRED (after end date), CANCELLATION_SCHEDULED, ACTIVE.</li>
 * <li>Version at a date: within the term, among versions effective on or
 * before the date, the latest effective date, then the highest version
 * number. A future-dated endorsement is therefore the latest version but
 * not the effective one until its date.</li>
 * <li>Current version: the version at the date, only while the policy has
 * coverage (ACTIVE or CANCELLATION_SCHEDULED).</li>
 * </ul>
 */
public final class PolicyStatusEvaluator {

    private static final Comparator<PolicyVersionRecord> VERSION_ORDER = Comparator
            .comparing(PolicyVersionRecord::effectiveDate)
            .thenComparingLong(PolicyVersionRecord::versionNumber);

    public PolicyStatus status(
            LocalDate startDate,
            LocalDate endDate,
            LocalDate outstandingCancellationDate,
            LocalDate date) {

        Objects.requireNonNull(startDate, "Start date is required");
        Objects.requireNonNull(endDate, "End date is required");
        Objects.requireNonNull(date, "Date is required");

        if (date.isBefore(startDate)) {
            return PolicyStatus.PENDING;
        }

        if (outstandingCancellationDate != null && !date.isBefore(outstandingCancellationDate)) {
            return PolicyStatus.CANCELLED;
        }

        if (date.isAfter(endDate)) {
            return PolicyStatus.EXPIRED;
        }

        if (outstandingCancellationDate != null) {
            return PolicyStatus.CANCELLATION_SCHEDULED;
        }

        return PolicyStatus.ACTIVE;
    }

    public PolicyStatus status(PolicySummary summary, LocalDate date) {
        return status(summary.startDate(), summary.endDate(), summary.cancellationEffectiveDate(), date);
    }

    public Optional<PolicyVersionRecord> versionAt(
            List<PolicyVersionRecord> versions,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate date) {

        Objects.requireNonNull(versions, "Versions are required");
        Objects.requireNonNull(date, "Date is required");

        if (date.isBefore(startDate) || date.isAfter(endDate)) {
            return Optional.empty();
        }

        return versions.stream()
                .filter(version -> version.isEffectiveOn(date))
                .max(VERSION_ORDER);
    }

    public Optional<PolicyVersionRecord> currentVersion(
            PolicySummary summary,
            List<PolicyVersionRecord> versions,
            LocalDate date) {

        if (!status(summary, date).hasCoverage()) {
            return Optional.empty();
        }

        return versionAt(versions, summary.startDate(), summary.endDate(), date);
    }

    public PolicyCancellationStatus cancellationStatus(PolicyCancellation cancellation, LocalDate date) {

        Objects.requireNonNull(cancellation, "Cancellation is required");
        Objects.requireNonNull(date, "Date is required");

        if (cancellation.storedStatus() == PolicyCancellationStatus.WITHDRAWN) {
            return PolicyCancellationStatus.WITHDRAWN;
        }

        return date.isBefore(cancellation.effectiveDate())
                ? PolicyCancellationStatus.SCHEDULED
                : PolicyCancellationStatus.EFFECTIVE;
    }
}
