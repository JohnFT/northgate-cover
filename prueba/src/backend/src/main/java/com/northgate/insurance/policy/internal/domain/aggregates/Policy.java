package com.northgate.insurance.policy.internal.domain.aggregates;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.events.CancellationScheduled;
import com.northgate.insurance.policy.internal.domain.events.EndorsementWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.CancellationWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.PolicyEndorsed;
import com.northgate.insurance.policy.internal.domain.events.PolicyIssued;
import com.northgate.insurance.policy.internal.domain.models.PolicyStatus;
import com.northgate.insurance.policy.internal.domain.valuobjects.BusinessInformation;
import com.northgate.insurance.policy.internal.domain.valuobjects.CancellationId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyTerm;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class Policy {
    private final PolicyId id;
    private final PolicyNumber policyNumber;
    private final UUID quoteId;

    private final BusinessInformation businessInformation;
    private final PolicyTerm policyTerm;
    private final MarketConfiguration marketConfiguration;

    private final Instant issuedAt;
    private final UserId issuedBy;

    private final List<PolicyVersion> versions;
    private final List<CancellationRequest> cancellations;

    private long version;
    private final long originalVersion;

    private final List<DomainEventInterface> domainEvents = new ArrayList<>();
    private static final Comparator<PolicyVersion> VERSION_ORDER = Comparator.comparing(PolicyVersion::effectiveDate)
            .thenComparingLong(PolicyVersion::versionNumber);

    private Policy(PolicyId id, PolicyNumber policyNumber, UUID quoteId, BusinessInformation businessInformation,
            PolicyTerm policyTerm, MarketConfiguration marketConfiguration, Instant issuedAt, UserId issuedBy,
            List<PolicyVersion> versions, List<CancellationRequest> cancellations, long version, long originalVersion) {

        this.id = Objects.requireNonNull(id);
        this.policyNumber = Objects.requireNonNull(policyNumber);
        this.quoteId = Objects.requireNonNull(quoteId);
        this.businessInformation = Objects.requireNonNull(businessInformation);
        this.policyTerm = Objects.requireNonNull(policyTerm);
        this.marketConfiguration = Objects.requireNonNull(marketConfiguration);
        this.issuedAt = Objects.requireNonNull(issuedAt);
        this.issuedBy = Objects.requireNonNull(issuedBy);
        this.versions = new ArrayList<>(
                List.copyOf(versions));
        this.cancellations = new ArrayList<>(
                cancellations.stream()
                        .map(CancellationRequest::copy)
                        .toList());
        this.version = version;
        this.originalVersion = originalVersion;

        validateState();
    }

    private void validateState() {
        if (version < 1) {
            throw new IllegalArgumentException("Aggregate version must be positive");
        }

        if (originalVersion < 0 || originalVersion > version) {
            throw new IllegalArgumentException("Invalid original aggregate version");
        }

        if (versions.isEmpty()) {
            throw new IllegalArgumentException(
                    "Policy must have at least one version");
        }

        validateVersions();

        validateCancellations();

        long withdrawals = versions.stream().filter(v -> v.withdrawnAt() != null).count() + cancellations.stream()
                .filter(CancellationRequest::isWithdrawn)
                .count();

        long expectedAggregateVersion = Math.addExact(
                Math.addExact(
                        (long) versions.size(),
                        cancellations.size()),
                withdrawals);

        if (version != expectedAggregateVersion) {
            throw new IllegalArgumentException(
                    "Inconsistent aggregate version");
        }

    }

    public static Policy issue(
            PolicyNumber policyNumber,
            UUID quoteId,
            BusinessInformation businessInformation,
            InsuredValue insuredValue,
            Money annualPremium,
            LocalDate startDate,
            UserId issuedBy,
            MarketConfiguration marketConfiguration,
            String reason,
            LocalDate today,
            Instant now) {

        Objects.requireNonNull(startDate);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);
        Objects.requireNonNull(issuedBy);

        validateStartDate(startDate, today);
        validateFinancialInformation(insuredValue, annualPremium, marketConfiguration);

        PolicyTerm policyTerm = PolicyTerm.create(startDate);
        PolicyVersion initialVersion = new PolicyVersion(1L, insuredValue, annualPremium, startDate, now, issuedBy,
                reason);

        Policy policy = new Policy(
                PolicyId.generate(),
                policyNumber,
                quoteId,
                businessInformation,
                policyTerm,
                marketConfiguration,
                now,
                issuedBy,
                List.of(initialVersion),
                List.of(),
                1L,
                0L);

        policy.registerEvent(new PolicyIssued(
                UUID.randomUUID(),
                policy.id.value(),
                policy.version,
                now,
                quoteId,
                policyNumber,
                businessInformation,
                insuredValue,
                annualPremium,
                policyTerm.startDate(),
                policyTerm.endDate(),
                marketConfiguration.id(),
                issuedBy,
                initialVersion.reason()));

        return policy;

    }

    private static void validateStartDate(
            LocalDate startDate,
            LocalDate today) {

        if (startDate.isBefore(today)) {
            throw new BusinessException(
                    ErrorCode.POLICY_START_DATE_IN_PAST,
                    "Policy cannot be issued with a start date in the past");
        }
    }

    private static void validateFinancialInformation(InsuredValue insuredValue, Money annualPremium,
            MarketConfiguration marketConfiguration) {
        Objects.requireNonNull(insuredValue);
        Objects.requireNonNull(annualPremium);
        Objects.requireNonNull(marketConfiguration);

        if (!insuredValue.currency().equals(marketConfiguration.currency())
                || !annualPremium.currency().equals(marketConfiguration.currency())) {
            throw new IllegalArgumentException("Currency does not match market configuration");
        }

        if (insuredValue.amount().compareTo(marketConfiguration.minimumInsuredValue()) < 0
                || insuredValue.amount().compareTo(marketConfiguration.maximumInsuredValue()) > 0) {
            throw new IllegalArgumentException("Insured value is outside market limits");
        }

        if (!annualPremium.isPositive() || annualPremium.amount().compareTo(marketConfiguration.minimumPremium()) < 0) {
            throw new IllegalArgumentException("Annual premium is below the minimum premium");
        }
    }

    public PolicyStatus getStatus(LocalDate today) {
        Objects.requireNonNull(today);

        if (policyTerm.isPending(today)) {
            return PolicyStatus.PENDING;
        }

        if (hasEffectiveCancellation(today)) {
            return PolicyStatus.CANCELLED;
        }

        if (policyTerm.isExpired(today)) {
            return PolicyStatus.EXPIRED;
        }

        if (hasScheduledCancellation(today)) {
            return PolicyStatus.CANCELLATION_SCHEDULED;
        }
        return PolicyStatus.ACTIVE;
    }

    private Optional<CancellationRequest> findOutstandingCancellation() {

        return cancellations.stream()
                .filter(cancellation -> !cancellation.isWithdrawn())
                .findFirst();
    }

    private boolean hasEffectiveCancellation(LocalDate today) {
        return findOutstandingCancellation().map(cancellations -> cancellations.isEffective(today)).orElse(false);
    }

    private boolean hasScheduledCancellation(LocalDate today) {
        return findOutstandingCancellation().map(cancellations -> cancellations.isScheduled(today)).orElse(false);
    }

    private void validateVersions() {
        List<PolicyVersion> orderedVersions = versions.stream()
                .sorted(Comparator.comparingLong(PolicyVersion::versionNumber)).toList();

        long expectedVersionNumber = 1L;

        for (PolicyVersion policyVersion : orderedVersions) {
            if (policyVersion.versionNumber() != expectedVersionNumber) {
                throw new IllegalArgumentException("Invalid policy version sequence");
            }

            if (!policyTerm.contains(policyVersion.effectiveDate())) {
                throw new IllegalArgumentException("Version effective date is outside policy term");
            }

            validateFinancialInformation(policyVersion.insuredValue(), policyVersion.annualPremium(),
                    marketConfiguration);

            expectedVersionNumber++;
        }
        if (!getInitialVersion().effectiveDate().equals(policyTerm.startDate())) {
            throw new IllegalArgumentException("Initial version must start with the policy term");
        }
    }

    public Optional<PolicyVersion> getVersionAt(LocalDate date) {

        Objects.requireNonNull(date);

        if (!policyTerm.contains(date)) {
            return Optional.empty();
        }

        return versions.stream()
                .filter(policyVersion -> policyVersion.isEffectiveOn(date))
                .max(VERSION_ORDER);
    }

    public PolicyVersion getLatestVersion() {

        return versions.stream()
                .max(Comparator.comparingLong(
                        PolicyVersion::versionNumber))
                .orElseThrow(() -> new IllegalStateException(
                        "Policy must have at least one version"));
    }

    public boolean hasCoverage(LocalDate today) {
        return getStatus(today).hasCoverage();
    }

    private long getNextVersionNumber() {
        return Math.incrementExact(
                getLatestVersion().versionNumber());
    }

    public Optional<Money> getAnnualPremium(LocalDate today) {

        return getCurrentVersion(today)
                .map(PolicyVersion::annualPremium);
    }

    public Optional<InsuredValue> getInsuredValue(LocalDate today) {

        return getCurrentVersion(today)
                .map(PolicyVersion::insuredValue);
    }

    public Optional<PolicyVersion> getCurrentVersion(LocalDate today) {

        Objects.requireNonNull(today);

        if (!hasCoverage(today)) {
            return Optional.empty();
        }

        return getVersionAt(today);
    }

    public PolicyVersion getInitialVersion() {

        return versions.stream()
                .filter(PolicyVersion::isInitialVersion)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Initial policy version not found"));
    }

    public List<PolicyVersion> getVersions() {

        return versions.stream()
                .sorted(VERSION_ORDER)
                .toList();
    }

    public PolicyVersion endorse(InsuredValue newInsuredValue, Money newAnnualPremium,
            LocalDate effectiveDate, UserId performedBy, String reason, LocalDate today, Instant now) {
        var newVersion = proposedVersion(newInsuredValue, newAnnualPremium, effectiveDate, performedBy, reason, today, now);
        var previousVersion = getVersionAt(effectiveDate).orElseThrow();
        long nextAggregateVersion = Math.incrementExact(version);

        versions.add(newVersion);

        this.version = nextAggregateVersion;

        registerEvent(new PolicyEndorsed(
                UUID.randomUUID(),
                id.value(),
                version,
                now,
                newVersion.versionNumber(),
                previousVersion.versionNumber(),
                previousVersion.insuredValue(),
                newVersion.insuredValue(),
                previousVersion.annualPremium(),
                newVersion.annualPremium(),
                effectiveDate,
                performedBy,
                newVersion.reason()));

        return newVersion;

    }

    private PolicyVersion proposedVersion(InsuredValue newInsuredValue, Money newAnnualPremium,
            LocalDate effectiveDate, UserId performedBy, String reason, LocalDate today, Instant now) {
        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);
        Objects.requireNonNull(performedBy);

        validateEndorsement(effectiveDate, today);
        validateEndorsedInsuredValue(newInsuredValue);
        validateFinancialInformation(newInsuredValue, newAnnualPremium, marketConfiguration);

        PolicyVersion previousVersion = getVersionAt(effectiveDate)
                .orElseThrow(() -> new IllegalStateException(
                        "No policy version found for effective date"));

        if (previousVersion.insuredValue().amount()
                .compareTo(newInsuredValue.amount()) == 0) {

            throw new BusinessException(
                    ErrorCode.INSURED_VALUE_UNCHANGED,
                    "The new insured value must differ from the existing insured value");
        }

        return new PolicyVersion(
                getNextVersionNumber(),
                newInsuredValue,
                newAnnualPremium,
                effectiveDate,
                now,
                performedBy,
                reason);

    }

    public Policy previewEndorsement(InsuredValue value, Money premium, LocalDate date,
            UserId actor, LocalDate today, Instant now) {
        var proposed = new ArrayList<>(versions);
        proposed.add(proposedVersion(value, premium, date, actor, "Simulation", today, now));
        return rehydrate(id, policyNumber, quoteId, businessInformation, policyTerm, marketConfiguration,
                issuedAt, issuedBy, proposed, cancellations, Math.incrementExact(version));
    }

    /**
     * Verifies that the policy accepts an endorsement effective on the given
     * date. Exposed so that application services can reject ineligible
     * requests before rating the new insured value.
     */
    public void validateEndorsement(
            LocalDate effectiveDate,
            LocalDate today) {

        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(today);

        rejectOutstandingCancellation(today);
        // One pending endorsement at a time: every endorsement is rated against the version in force.
        versions.stream().filter(v -> !v.isInitialVersion() && v.withdrawnAt() == null && v.effectiveDate().isAfter(today))
                .max(Comparator.comparingLong(PolicyVersion::versionNumber)).ifPresent(v -> {
                    throw new BusinessException(ErrorCode.ENDORSEMENT_ALREADY_SCHEDULED, "An endorsement is pending",
                            Map.of("effectiveDate", v.effectiveDate().toString(), "versionNumber", v.versionNumber()));
                });

        if (!getStatus(today).allowsEndorsement()) {
            throw new BusinessException(
                    ErrorCode.POLICY_NOT_ACTIVE,
                    "Only active policies can be endorsed");
        }

        validateEffectiveDate(
                effectiveDate,
                today,
                "Endorsement");
    }

    private void validateEndorsedInsuredValue(
            InsuredValue insuredValue) {

        Objects.requireNonNull(insuredValue);

        if (!insuredValue.currency().equals(
                marketConfiguration.currency())) {

            throw new BusinessException(
                    ErrorCode.INVALID_CURRENCY,
                    "Insured value currency does not match the policy currency");
        }

        if (insuredValue.amount().compareTo(
                marketConfiguration.minimumInsuredValue()) < 0
                || insuredValue.amount().compareTo(
                        marketConfiguration.maximumInsuredValue()) > 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value is outside market limits",
                    Map.of(
                            "minimum", marketConfiguration.minimumInsuredValue(),
                            "maximum", marketConfiguration.maximumInsuredValue(),
                            "currency", marketConfiguration.currency().getCurrencyCode()));
        }
    }

    private void validateEffectiveDate(
            LocalDate effectiveDate,
            LocalDate today,
            String operation) {

        if (effectiveDate.isBefore(today)) {
            throw new BusinessException(
                    ErrorCode.INVALID_EFFECTIVE_DATE,
                    operation + " effective date cannot be in the past");
        }

        if (!policyTerm.contains(effectiveDate)) {
            throw new BusinessException(
                    ErrorCode.INVALID_EFFECTIVE_DATE,
                    operation + " effective date must be within the policy term");
        }
    }

    /**
     * Specific cancellation errors take precedence over the generic
     * POLICY_NOT_ACTIVE error so that clients learn why the policy is
     * no longer modifiable.
     */
    private void rejectOutstandingCancellation(LocalDate today) {

        var outstanding = findOutstandingCancellation();

        if (outstanding.isEmpty()) {
            return;
        }

        if (outstanding.get().isEffective(today)) {
            throw new BusinessException(
                    ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    "Policy has been cancelled");
        }

        throw new BusinessException(
                ErrorCode.CANCELLATION_ALREADY_SCHEDULED,
                "Policy already has a scheduled cancellation");
    }

    public CancellationRequest cancel(
            LocalDate effectiveDate,
            UserId performedBy,
            String reason,
            LocalDate today,
            Instant now) {

        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(performedBy);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);

        validateCancellation(today, effectiveDate);

        CancellationRequest cancellation = CancellationRequest.creat(effectiveDate, performedBy, reason, today, now);

        long nextAggregateVersion = Math.incrementExact(version);

        cancellations.add(cancellation);
        this.version = nextAggregateVersion;

        registerEvent(new CancellationScheduled(
                UUID.randomUUID(),
                id.value(),
                version,
                now,
                cancellation.getId(),
                cancellation.getEffectiveDate(),
                performedBy,
                cancellation.getReason()));

        return cancellation.copy();
    }

    public void validateCancellation(
            LocalDate today,
            LocalDate effectiveDate) {

        rejectOutstandingCancellation(today);

        if (!getStatus(today).allowsCancellation()) {
            throw new BusinessException(
                    ErrorCode.POLICY_NOT_ACTIVE,
                    "Only active policies can be cancelled");
        }

        validateEffectiveDate(
                effectiveDate,
                today,
                "Cancellation");
    }

    public PolicyVersion withdrawEndorsement(long number, UserId actor, String reason, LocalDate today, Instant now) {
        // The latest version still standing: withdrawn ones are skipped so that, after withdrawing it, an older
        // pending endorsement (created before the one-pending rule) can be withdrawn too.
        var v = versions.stream().filter(candidate -> candidate.withdrawnAt() == null)
                .max(Comparator.comparingLong(PolicyVersion::versionNumber)).orElseThrow();
        if (number != v.versionNumber() || v.isInitialVersion() || !v.effectiveDate().isAfter(today)) {
            throw new BusinessException(ErrorCode.ENDORSEMENT_NOT_PENDING, "Only the latest pending endorsement can be withdrawn");
        }
        if (reason.isBlank()) throw new IllegalArgumentException("Withdrawal reason required");
        var withdrawn = new PolicyVersion(number, v.insuredValue(), v.annualPremium(), v.effectiveDate(),
                v.createdAt(), v.createdBy(), v.reason(), Objects.requireNonNull(now), Objects.requireNonNull(actor), reason.strip());
        versions.set(versions.indexOf(v), withdrawn);
        version = Math.incrementExact(version);
        registerEvent(new EndorsementWithdrawn(UUID.randomUUID(), id.value(), version, now, number, v.effectiveDate(), actor, reason.strip()));
        return withdrawn;
    }

    public CancellationRequest withdrawCancellation(
            UserId performedBy,
            String reason,
            LocalDate today,
            Instant now) {

        Objects.requireNonNull(performedBy);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);

        CancellationRequest cancellation = findOutstandingCancellation()
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.CANCELLATION_NOT_SCHEDULED,
                        "Policy has no scheduled cancellation"));

        validateCancellationWithdrawal(cancellation, today);

        long nextAggregateVersion = Math.incrementExact(version);

        cancellation.withdraw(
                performedBy,
                reason,
                today,
                now);

        this.version = nextAggregateVersion;

        registerEvent(new CancellationWithdrawn(
                UUID.randomUUID(),
                id.value(),
                version,
                now,
                cancellation.getId(),
                cancellation.getEffectiveDate(),
                performedBy,
                cancellation.getWithdrawalReason()));

        return cancellation.copy();
    }

    private void validateCancellationWithdrawal(
            CancellationRequest cancellation,
            LocalDate today) {

        // A cancellation can only be withdrawn strictly before its effective date.
        if (cancellation.isEffective(today)) {
            throw new BusinessException(
                    ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    "Cancellation cannot be withdrawn on or after its effective date");
        }

        if (!getStatus(today).allowsCancellationWithdrawal()) {
            throw new BusinessException(
                    ErrorCode.POLICY_NOT_ACTIVE,
                    "Only scheduled cancellations of in-force policies can be withdrawn");
        }
    }

    private void registerEvent(DomainEventInterface event) {

        domainEvents.add(Objects.requireNonNull(event));
    }

    public List<DomainEventInterface> pullDomainEvents() {

        List<DomainEventInterface> events = List.copyOf(domainEvents);

        domainEvents.clear();

        return events;
    }

    public long getVersion() {
        return version;
    }

    public long getOriginalVersion() {
        return originalVersion;
    }

    public boolean isNew() {
        return originalVersion == 0;
    }

    public boolean hasChanges() {
        return version > originalVersion;
    }

    public static Policy rehydrate(
            PolicyId id,
            PolicyNumber policyNumber,
            UUID quoteId,
            BusinessInformation businessInformation,
            PolicyTerm policyTerm,
            MarketConfiguration marketConfiguration,
            Instant issuedAt,
            UserId issuedBy,
            List<PolicyVersion> versions,
            List<CancellationRequest> cancellations,
            long version) {

        return new Policy(
                id,
                policyNumber,
                quoteId,
                businessInformation,
                policyTerm,
                marketConfiguration,
                issuedAt,
                issuedBy,
                versions,
                cancellations,
                version,
                version);
    }

    public PolicyId getId() {
        return id;
    }

    public PolicyNumber getPolicyNumber() {
        return policyNumber;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public BusinessInformation getBusinessInformation() {
        return businessInformation;
    }

    public PolicyTerm getPolicyTerm() {
        return policyTerm;
    }

    public MarketConfiguration getMarketConfiguration() {
        return marketConfiguration;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public UserId getIssuedBy() {
        return issuedBy;
    }

    public List<CancellationRequest> getCancellations() {

        return cancellations.stream()
                .map(CancellationRequest::copy)
                .toList();
    }

    public Optional<CancellationRequest> getOutstandingCancellation() {

        return findOutstandingCancellation()
                .map(CancellationRequest::copy);
    }

    private void validateCancellations() {

        Set<CancellationId> cancellationIds = new HashSet<>();

        long outstandingCancellations = 0;

        for (CancellationRequest cancellation : cancellations) {

            if (!cancellationIds.add(cancellation.getId())) {
                throw new IllegalArgumentException(
                        "Duplicate cancellation identifier");
            }

            if (!policyTerm.contains(
                    cancellation.getEffectiveDate())) {

                throw new IllegalArgumentException(
                        "Cancellation date is outside policy term");
            }

            if (cancellation.getRequestedAt().isBefore(issuedAt)) {
                throw new IllegalArgumentException(
                        "Cancellation cannot precede policy issuance");
            }

            if (!cancellation.isWithdrawn()) {
                outstandingCancellations++;
            }
        }

        if (outstandingCancellations > 1) {
            throw new IllegalArgumentException(
                    "Policy cannot have multiple outstanding cancellations");
        }
    }
}
