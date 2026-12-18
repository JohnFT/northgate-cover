package com.northgate.insurance.quotation.internal.domain.aggregates;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.quotation.internal.domain.enums.QuoteStatus;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.quotation.internal.domain.events.QuoteApproved;
import com.northgate.insurance.quotation.internal.domain.events.QuoteCreated;
import com.northgate.insurance.quotation.internal.domain.events.QuoteIssued;
import com.northgate.insurance.quotation.internal.domain.events.QuoteRejected;
import com.northgate.insurance.quotation.internal.domain.service.QuoteReviewService;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteValidity;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class Quote {
    public static final int START_DATE_WINDOW_DAYS = 60;

    private final QuoteId id;
    private final BusinessInformation businessInformation;
    private final InsuredValue insuredValue;
    private final Money annualPremium;
    private final LocalDate startDate;
    private final QuoteValidity validity;
    private final MarketConfiguration marketConfiguration;
    private final List<DomainEventInterface> domainEvents = new ArrayList<>();
    private UUID policyId;

    private QuoteStatus status;
    private ReviewStatus reviewStatus;

    private long version;
    private final long originalVersion;

    private Quote(
            QuoteId id,
            BusinessInformation businessInformation,
            InsuredValue insuredValue,
            Money annualPremium,
            LocalDate startDate,
            QuoteValidity validity,
            MarketConfiguration marketConfiguration,
            QuoteStatus status,
            ReviewStatus reviewStatus,
            UUID policyId,
            long version,
            long originalVersion) {

        this.id = Objects.requireNonNull(id);
        this.businessInformation = Objects.requireNonNull(businessInformation);
        this.insuredValue = Objects.requireNonNull(insuredValue);
        this.annualPremium = Objects.requireNonNull(annualPremium);
        this.startDate = Objects.requireNonNull(startDate);
        this.validity = Objects.requireNonNull(validity);
        this.marketConfiguration = Objects.requireNonNull(marketConfiguration);

        this.status = Objects.requireNonNull(status);
        this.reviewStatus = Objects.requireNonNull(reviewStatus);
        this.policyId = policyId;
        this.version = version;
        this.originalVersion = originalVersion;

        validateState();
    }

    private void validateState() {

        if (version < 1) {
            throw new IllegalArgumentException(
                    "Quote version must be greater than zero.");
        }

        if (originalVersion < 0 || originalVersion > version) {
            throw new IllegalArgumentException(
                    "Invalid original quote version.");
        }

        if (status == QuoteStatus.EXPIRED) {
            throw new IllegalArgumentException(
                    "Expired status must be derived from validity");
        }

        if (status == QuoteStatus.ISSUED) {

            if (policyId == null) {
                throw new IllegalArgumentException(
                        "Issued quote must have a policy ID");
            }

            if (!reviewStatus.allowsIssuance()) {
                throw new IllegalArgumentException(
                        "Issued quote must have an eligible review status");
            }

        } else if (policyId != null) {
            throw new IllegalArgumentException(
                    "Open quote cannot have a policy ID");
        }
    }

    public void registerEvent(DomainEventInterface event) {
        domainEvents.add(Objects.requireNonNull(event));
    }

    public List<DomainEventInterface> pullDomainEvents() {
        var events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public static Quote create(BusinessInformation businessInformation, InsuredValue insuredValue, Money annualPremium,
            LocalDate startDate, QuoteValidity validity, MarketConfiguration marketConfiguration, LocalDate today,
            Instant now, UserId createdBy, String reason) {
        Objects.requireNonNull(businessInformation);
        Objects.requireNonNull(insuredValue);
        Objects.requireNonNull(annualPremium);
        Objects.requireNonNull(startDate);
        Objects.requireNonNull(validity);
        Objects.requireNonNull(marketConfiguration);
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);

        validateStartDate(startDate, today);
        validateCurrency(
                insuredValue,
                annualPremium,
                marketConfiguration);
        validateInsuredValue(insuredValue, marketConfiguration);
        validatePremium(annualPremium, marketConfiguration);
        validateValidity(validity, now);
        validateAuditInformation(createdBy, reason);

        if (!validity.createdAt().equals(now)) {
            throw new IllegalArgumentException(
                    "Quote creation time must match validity creation time");
        }

        QuoteReviewService reviewService = new QuoteReviewService();

        ReviewStatus reviewStatus = reviewService.evaluate(
                insuredValue,
                marketConfiguration);

        Quote quote = new Quote(
                QuoteId.generate(),
                businessInformation,
                insuredValue,
                annualPremium,
                startDate,
                validity,
                marketConfiguration,
                QuoteStatus.OPEN,
                reviewStatus,
                null,
                1L,
                0L);

        quote.registerEvent(new QuoteCreated(
                UUID.randomUUID(),
                quote.id.value(),
                quote.version,
                now,
                quote.businessInformation,
                quote.insuredValue,
                quote.annualPremium,
                quote.startDate,
                quote.validity.expiredAt(),
                quote.reviewStatus,
                quote.marketConfiguration.id().marketId(),
                quote.marketConfiguration.id().version(),
                createdBy,
                reason.strip()));
        return quote;

    }

    private static void validateAuditInformation(UserId performedBy, String reason) {
        Objects.requireNonNull(performedBy,
                "Performed by is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }
    }

    private static void validateStartDate(LocalDate startDate, LocalDate today) {
        if (startDate.isBefore(today) || startDate.isAfter(today.plusDays(START_DATE_WINDOW_DAYS))) {
            throw new BusinessException(ErrorCode.INVALID_START_DATE,
                    "Start date must be between today and next " + START_DATE_WINDOW_DAYS + " days");
        }
    }

    private static void validateCurrency(
            InsuredValue insuredValue,
            Money annualPremium,
            MarketConfiguration configuration) {
        if (!configuration.currency().equals(insuredValue.currency())
                || !configuration.currency().equals(annualPremium.currency())) {

            throw new IllegalArgumentException(
                    "Invalid currency for market");
        }
    }

    private static void validateInsuredValue(
            InsuredValue insuredValue,
            MarketConfiguration configuration) {
        if (insuredValue.amount()
                .compareTo(configuration.minimumInsuredValue()) < 0
                || insuredValue.amount()
                        .compareTo(configuration.maximumInsuredValue()) > 0) {

            throw new IllegalArgumentException(
                    "Insured value is outside allowed range");
        }
    }

    private static void validatePremium(Money annualPremium, MarketConfiguration configuration) {
        if (!annualPremium.isPositive() || annualPremium.amount().compareTo(configuration.minimumPremium()) < 0) {

            throw new IllegalArgumentException(
                    "Annual premium is below the minimum allowed");
        }
    }

    private static void validateValidity(QuoteValidity validity, Instant now) {
        if (!validity.isValid(now)) {
            throw new IllegalArgumentException("Quote validity is not active");
        }
    }

    public QuoteId getId() {
        return id;
    }

    public BusinessInformation getBusinessInformation() {
        return businessInformation;
    }

    public InsuredValue getInsuredValue() {
        return insuredValue;
    }

    public Money getAnnualPremium() {
        return annualPremium;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public QuoteValidity getValidity() {
        return validity;
    }

    public MarketConfiguration getMarketConfiguration() {
        return marketConfiguration;
    }

    public ReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public long getVersion() {
        return version;
    }

    public UUID getPolicyId() {
        return policyId;
    }

    public QuoteStatus getStatus() {
        return status;
    }

    public QuoteStatus getStatus(Instant now) {
        Objects.requireNonNull(now);

        if (status == QuoteStatus.ISSUED) {
            return QuoteStatus.ISSUED;
        }
        if (validity.isExpired(now)) {
            return QuoteStatus.EXPIRED;
        }

        return QuoteStatus.OPEN;
    }

    public long getOriginalVersion() {
        return originalVersion;
    }

    public boolean isNew() {
        return originalVersion == 0L;
    }

    public boolean hasChanges() {
        return version > originalVersion;
    }

    public boolean isOpen(Instant now) {
        return getStatus(now) == QuoteStatus.OPEN;
    }

    public boolean isExpired(Instant now) {
        return getStatus(now) == QuoteStatus.EXPIRED;
    }

    public boolean isIssued(Instant now) {
        return getStatus(now) == QuoteStatus.ISSUED;
    }

    public void approve(Instant now, UserId approvedBy, String reason) {
        validateReviewTransition(now);
        validateAuditInformation(approvedBy, reason);

        this.reviewStatus = ReviewStatus.APPROVED;
        this.version++;

        registerEvent(new QuoteApproved(UUID.randomUUID(), this.id.value(), this.version, now, approvedBy,
                reason.strip()));
    }

    public void reject(
            Instant now,
            UserId rejectedBy,
            String reason) {
        validateReviewTransition(now);
        validateAuditInformation(rejectedBy, reason);

        this.reviewStatus = ReviewStatus.REJECTED;
        this.version++;

        registerEvent(new QuoteRejected(
                UUID.randomUUID(),
                this.id.value(),
                this.version,
                now,
                rejectedBy,
                reason.strip()));
    }

    private void validateReviewTransition(Instant now) {
        Objects.requireNonNull(now);

        if (isIssued(now)) {
            throw new BusinessException(
                    ErrorCode.QUOTE_ALREADY_ISSUED,
                    "Quote has already been issued");
        }

        if (validity.isExpired(now)) {
            throw new BusinessException(
                    ErrorCode.QUOTE_EXPIRED,
                    "Quote has expired");
        }

        if (!validity.isValid(now)) {
            throw new IllegalStateException(
                    "Quote is not valid at the current instant");
        }

        if (reviewStatus != ReviewStatus.PENDING) {
            throw new BusinessException(
                    ErrorCode.QUOTE_REVIEW_NOT_PENDING,
                    "Quote is not pending manual review");
        }
    }

    public void markAsIssued(UUID policyId,
            Instant now,
            LocalDate today,
            UserId issuedBy,
            String reason) {
        validateIssuance(now, today);
        validateAuditInformation(issuedBy, reason);

        this.policyId = policyId;
        this.status = QuoteStatus.ISSUED;
        this.version++;
        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        registerEvent(new QuoteIssued(
                UUID.randomUUID(),
                this.id.value(),
                this.version,
                now,
                this.policyId,
                issuedBy,
                reason.strip()));
    }

    public void validateIssuance(Instant now, LocalDate today) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(today);

        if (isIssued(now)) {
            throw new BusinessException(
                    ErrorCode.QUOTE_ALREADY_ISSUED,
                    "Quote has already been issued");
        }

        if (validity.isExpired(now)) {
            throw new BusinessException(
                    ErrorCode.QUOTE_EXPIRED,
                    "Quote has expired");
        }

        if (!validity.isValid(now)) {
            throw new IllegalStateException(
                    "Quote is not valid at the current instant");
        }

        if (reviewStatus == ReviewStatus.REJECTED) {
            throw new BusinessException(
                    ErrorCode.QUOTE_REJECTED,
                    "Quote was rejected during manual review");
        }

        if (!reviewStatus.allowsIssuance()) {
            throw new BusinessException(
                    ErrorCode.QUOTE_REVIEW_REQUIRED,
                    "Quote requires manual approval before issuance");
        }

        if (startDate.isBefore(today)) {
            throw new BusinessException(
                    ErrorCode.POLICY_START_DATE_IN_PAST,
                    "Policy cannot be issued with a start date in the past");
        }

    }

    public static Quote rehydrate(
            QuoteId id,
            BusinessInformation businessInformation,
            InsuredValue insuredValue,
            Money annualPremium,
            LocalDate startDate,
            QuoteValidity validity,
            MarketConfiguration marketConfiguration,
            QuoteStatus status,
            ReviewStatus reviewStatus,
            UUID policyId,
            long version) {
        return new Quote(
                id,
                businessInformation,
                insuredValue,
                annualPremium,
                startDate,
                validity,
                marketConfiguration,
                status,
                reviewStatus,
                policyId,
                version,
                version);
    }
}
