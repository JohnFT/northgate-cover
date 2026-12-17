package com.northgate.insurance.policy.internal.domain.aggregates;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.events.CancellationScheduled;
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

        long withdrawals = cancellations.stream()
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
            throw new IllegalArgumentException(
                    "Policy start date cannot be in the past");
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
        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);
        Objects.requireNonNull(performedBy);

        validateEndorsement(today, effectiveDate);
        validateFinancialInformation(newInsuredValue, newAnnualPremium, marketConfiguration);

        PolicyVersion previousVersion = getVersionAt(effectiveDate)
                .orElseThrow(() -> new IllegalArgumentException("Applicable policy version not found"));

        if (previousVersion.insuredValue().amount()
                .compareTo(newInsuredValue.amount()) == 0) {

            throw new IllegalArgumentException(
                    "New insured value must be different");
        }

        PolicyVersion newVersion = new PolicyVersion(
                getNextVersionNumber(),
                newInsuredValue,
                newAnnualPremium,
                effectiveDate,
                now,
                performedBy,
                reason);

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

    private void validateEndorsement(
            LocalDate today,
            LocalDate effectiveDate) {
        if (!getStatus(today).allowsEndorsement()) {
            throw new IllegalStateException(
                    "Only active policies can be endorsed");
        }

        if (effectiveDate.isBefore(today)) {
            throw new IllegalArgumentException(
                    "Endorsement cannot be retroactive");
        }

        if (!policyTerm.contains(effectiveDate)) {
            throw new IllegalArgumentException(
                    "Endorsement effective date is outside policy term");
        }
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

    private void validateCancellation(
            LocalDate today,
            LocalDate effectiveDate) {

        if (!getStatus(today).allowsCancellation()) {
            throw new IllegalStateException(
                    "Only active policies can be cancelled");
        }

        if (effectiveDate.isBefore(today)) {
            throw new IllegalArgumentException(
                    "Cancellation cannot be retroactive");
        }

        if (!policyTerm.contains(effectiveDate)) {
            throw new IllegalArgumentException(
                    "Cancellation effective date is outside policy term");
        }
    }

    public CancellationRequest withdrawCancellation(
            UserId performedBy,
            String reason,
            LocalDate today,
            Instant now) {

        Objects.requireNonNull(performedBy);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);

        validateCancellationWithdrawal(today);

        CancellationRequest cancellation = findOutstandingCancellation()
                .orElseThrow(() -> new IllegalStateException(
                        "Cancellation request not found"));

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

    private void validateCancellationWithdrawal(LocalDate today) {

        if (!getStatus(today).allowsCancellationWithdrawal()) {
            throw new IllegalStateException(
                    "Only scheduled cancellations can be withdrawn");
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
