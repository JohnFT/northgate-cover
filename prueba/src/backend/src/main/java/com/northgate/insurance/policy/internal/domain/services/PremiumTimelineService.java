package com.northgate.insurance.policy.internal.domain.services;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.models.ExpectedEndorsementPremium;
import com.northgate.insurance.shared.Money;

public class PremiumTimelineService {

    private static final Comparator<PolicyVersion> TIMELINE_ORDER = Comparator.comparing(PolicyVersion::effectiveDate)
            .thenComparingLong(PolicyVersion::versionNumber);

    private final ProrationService prorationService;

    public PremiumTimelineService(
            ProrationService prorationService) {

        this.prorationService = Objects.requireNonNull(prorationService);
    }

    public List<PolicyVersion> buildTimeline(Policy policy) {

        Objects.requireNonNull(policy);

        return policy.getVersions()
                .stream()
                .filter(v -> v.withdrawnAt() == null).sorted(TIMELINE_ORDER)
                .toList();
    }

    private Optional<LocalDate> resolveCancellationDate(
            Policy policy) {

        return policy.getOutstandingCancellation()
                .map(CancellationRequest::getEffectiveDate);
    }

    public List<ExpectedEndorsementPremium> calculateExpectedEndorsements(Policy policy) {

        Objects.requireNonNull(policy);

        List<PolicyVersion> timeline = buildTimeline(policy);

        Optional<LocalDate> cancellationDate = resolveCancellationDate(policy);

        List<ExpectedEndorsementPremium> expectedEndorsements = new ArrayList<>();

        PolicyVersion previousVersion = timeline.getFirst();

        for (int index = 1; index < timeline.size(); index++) {

            PolicyVersion currentVersion = timeline.get(index);

            boolean excludedByCancellation = cancellationDate
                    .map(date -> !currentVersion.effectiveDate()
                            .isBefore(date))
                    .orElse(false);

            Money expectedAmount = excludedByCancellation

                    ? Money.zero(
                            currentVersion.annualPremium().currency())

                    : prorationService.calculateEndorsement(
                            previousVersion.annualPremium(),
                            currentVersion.annualPremium(),
                            policy.getPolicyTerm(),
                            currentVersion.effectiveDate());

            expectedEndorsements.add(
                    new ExpectedEndorsementPremium(
                            currentVersion.versionNumber(),
                            currentVersion.effectiveDate(),
                            previousVersion.annualPremium(),
                            currentVersion.annualPremium(),
                            expectedAmount,
                            excludedByCancellation));

            previousVersion = currentVersion;
        }

        return List.copyOf(expectedEndorsements);
    }

    public Money getAnnualPremiumBeforeCancellation(
            Policy policy,
            LocalDate cancellationDate) {

        Objects.requireNonNull(policy);
        Objects.requireNonNull(cancellationDate);

        if (!policy.getPolicyTerm().contains(cancellationDate)) {

            throw new IllegalArgumentException(
                    "Cancellation date must be within policy term");
        }

        return buildTimeline(policy)
                .stream()
                .filter(version -> version.versionNumber() == 1
                        || version.effectiveDate()
                                .isBefore(cancellationDate))
                .reduce((previous, current) -> current)
                .orElseThrow(() -> new IllegalStateException(
                        "Initial policy version not found"))
                .annualPremium();
    }

    public Money calculateExpectedCancellationRefund(
            Policy policy,
            LocalDate cancellationDate) {

        Money annualPremium = getAnnualPremiumBeforeCancellation(
                policy,
                cancellationDate);

        return prorationService.calculateCancellation(
                annualPremium,
                policy.getPolicyTerm(),
                cancellationDate);
    }
}