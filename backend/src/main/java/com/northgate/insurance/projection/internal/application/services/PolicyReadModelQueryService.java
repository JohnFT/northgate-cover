package com.northgate.insurance.projection.internal.application.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionPage;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellationView;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetails;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetailsView;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySearchCriteria;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummary;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummaryView;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementRecord;
import com.northgate.insurance.projection.internal.application.ports.PolicyQueryRepositoryInterface;

/**
 * Policy queries evaluated for a business date. The default date is today
 * in the injected clock's zone, the same derivation the policy command
 * handlers use.
 */
public final class PolicyReadModelQueryService {

    private final PolicyQueryRepositoryInterface repository;

    private final PolicyStatusEvaluator evaluator = new PolicyStatusEvaluator();

    private final Clock clock;

    public PolicyReadModelQueryService(PolicyQueryRepositoryInterface repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), clock.getZone());
    }

    public Optional<PolicySummaryView> findSummary(UUID policyId, LocalDate asOf) {
        return repository.findSummary(policyId)
                .map(summary -> toView(summary, repository.findVersions(policyId), asOf));
    }

    public Optional<PolicyDetailsView> findDetails(UUID policyId, LocalDate asOf) {

        Optional<PolicySummary> summary = repository.findSummary(policyId);
        Optional<PolicyDetails> details = repository.findDetails(policyId);

        if (summary.isEmpty() || details.isEmpty()) {
            return Optional.empty();
        }

        List<PolicyVersionRecord> versions = repository.findVersions(policyId);

        PolicyCancellationView cancellation = details.get().cancellation()
                .map(stored -> new PolicyCancellationView(
                        stored.cancellationId(),
                        evaluator.cancellationStatus(stored, asOf),
                        stored.effectiveDate(),
                        stored.requestedAt(),
                        stored.requestedBy(),
                        stored.reason(),
                        stored.withdrawnAt(),
                        stored.withdrawnBy(),
                        stored.withdrawalReason()))
                .orElse(null);

        return Optional.of(new PolicyDetailsView(
                toView(summary.get(), versions, asOf),
                details.get().marketId(),
                details.get().marketVersion(),
                details.get().issuedBy(),
                details.get().issueReason(),
                cancellation,
                versions));
    }

    public ProjectionPage<PolicySummaryView> search(
            PolicySearchCriteria criteria,
            PageQuery page,
            LocalDate asOf) {

        ProjectionPage<PolicySummary> summaries = repository.search(criteria, asOf, page);

        Map<UUID, List<PolicyVersionRecord>> versions = repository.findVersions(
                summaries.content().stream().map(PolicySummary::policyId).toList());

        return summaries.map(summary -> toView(
                summary,
                versions.getOrDefault(summary.policyId(), List.of()),
                asOf));
    }

    public ProjectionPage<PremiumMovementRecord> findMovements(UUID policyId, PageQuery page) {
        return repository.findMovements(policyId, page);
    }

    private PolicySummaryView toView(
            PolicySummary summary,
            List<PolicyVersionRecord> versions,
            LocalDate asOf) {

        Optional<PolicyVersionRecord> current = evaluator.currentVersion(summary, versions, asOf);

        return new PolicySummaryView(
                summary.policyId(),
                summary.policyNumber(),
                summary.quoteId(),
                summary.businessName(),
                summary.businessType(),
                summary.startDate(),
                summary.endDate(),
                summary.currency(),
                evaluator.status(summary, asOf),
                summary.cancellationEffectiveDate(),
                summary.latestVersionNumber(),
                current.map(PolicyVersionRecord::versionNumber).orElse(null),
                current.map(PolicyVersionRecord::insuredValue).orElse(null),
                current.map(PolicyVersionRecord::annualPremium).orElse(null),
                summary.netPremium(),
                summary.issuedAt(),
                summary.stamp().aggregateVersion(),
                summary.stamp().projectedAt(),
                asOf);
    }
}
