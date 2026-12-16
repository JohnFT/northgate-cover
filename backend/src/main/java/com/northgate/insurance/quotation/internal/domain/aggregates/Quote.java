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
import com.northgate.insurance.quotation.internal.domain.service.QuoteReviewService;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteValidity;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public class Quote {

    private final QuoteId id;
    private final BusinessInformation businessInformation;
    private final InsuredValue insuredValue;
    private final Money annualPremium;
    private final LocalDate startDate;
    private final QuoteValidity validity;
    private final MarketConfiguration marketConfiguration;
    private final List<DomainEventInterface> domainEvents = new ArrayList<>();
    private UUID polycyId;

    private QuoteStatus status;
    private ReviewStatus reviewStatus;

    private long version;

    private Quote(QuoteId id,
            BusinessInformation businessInformation,
            InsuredValue insuredValue,
            Money annualPremium,
            LocalDate startDate,
            QuoteValidity validity,
            MarketConfiguration marketConfiguration,
            ReviewStatus reviewStatus) {
        this.id = Objects.requireNonNull(id);
        this.businessInformation = Objects.requireNonNull(businessInformation);
        this.insuredValue = Objects.requireNonNull(insuredValue);
        this.annualPremium = Objects.requireNonNull(annualPremium);
        this.startDate = Objects.requireNonNull(startDate);
        this.validity = Objects.requireNonNull(validity);
        this.marketConfiguration = Objects.requireNonNull(marketConfiguration);
        this.reviewStatus = Objects.requireNonNull(reviewStatus);
        this.version = 1;

    }

    public void registerEvent(DomainEventInterface event) {
        domainEvents.add(Objects.requireNonNull(event));
    }

    public static Quote create(BusinessInformation businessInformation, InsuredValue insuredValue, Money annualPremium,
            LocalDate startDate, QuoteValidity validity, MarketConfiguration marketConfiguration, LocalDate today,
            Instant now) {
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

        if (!validity.createdAt().equals(now)) {
            throw new IllegalArgumentException(
                    "Quote creation time must match validity creation time");
        }

        QuoteReviewService reviewService = new QuoteReviewService();

        ReviewStatus reviewStatus = reviewService.evaluate(
                insuredValue,
                marketConfiguration);

        Quote quote = new Quote(QuoteId.generate(), businessInformation, insuredValue, annualPremium, startDate,
                validity,
                marketConfiguration, reviewStatus);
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
                quote.marketConfiguration.marketId(),
                quote.marketConfiguration.version()));
        return quote;

    }

    private static void validateAuditInfromation(String actor, String reason) {
        if (actor == null || actor.isBlank()) {
            throw new IllegalArgumentException(
                    "Actor is required");
        }

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }
    }

    private static void validateStartDate(LocalDate startDate, LocalDate today) {
        if (startDate.isBefore(today) || startDate.isAfter(today.plusDays(60))) {
            throw new IllegalArgumentException("Start date must be between today and next 60 days");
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
        if (!annualPremium.isNegative() || annualPremium.amount().compareTo(configuration.minimumPremium()) < 0) {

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

    public BusinessInformation getBusiness() {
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

    public boolean isOpen(Instant now) {
        return getStatus(now) == QuoteStatus.OPEN;
    }

    public boolean isExpired(Instant now) {
        return getStatus(now) == QuoteStatus.EXPIRED;
    }

    public boolean isIssued(Instant now) {
        return getStatus(now) == QuoteStatus.ISSUED;
    }

    public void approve(Instant now, String approvedBy, String reason) {
        validateReviewTransition(now);
        validateAuditInfromation(approvedBy, reason);

        this.reviewStatus = ReviewStatus.APPROVED;
        this.version++;

        registerEvent(new QuoteApproved(UUID.randomUUID(), this.id.value(), this.version, now, approvedBy.strip(),
                reason.strip()));
    }

    public void reject(Instant now) {
        validateReviewTransition(now);
        this.reviewStatus = ReviewStatus.REJECTED;
        this.version++;
    }

    private void validateReviewTransition(Instant now) {
        Objects.requireNonNull(now);

        if (isIssued(now)) {
            throw new IllegalArgumentException("Quote has already been issued");
        }

        if (!validity.isValid(now)) {
            throw new IllegalArgumentException("Quote is not valid at the current time");
        }

        if (reviewStatus != ReviewStatus.PENDING) {
            throw new IllegalArgumentException("Quote is not pending manul review");
        }
    }

    public void markAsIssued(UUID policyId,
            Instant now,
            LocalDate today,
            String issuedBy,
            String reason) {
        validateIssuance(now, today);

        this.status = QuoteStatus.ISSUED;
        this.version++;
    }

    private void validateIssuance(Instant now, LocalDate today) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(today);

        if (isIssued(now)) {
            throw new IllegalStateException(
                    "Quote has already been issued");
        }

        if (!validity.isValid(now)) {
            throw new IllegalStateException(
                    "Quote is not valid at the current time");
        }

        if (!reviewStatus.allowsIssuance()) {
            throw new IllegalStateException(
                    "Quote review does not allow issuance");
        }

        if (startDate.isBefore(today)) {
            throw new IllegalStateException(
                    "Policy start date cannot be in the past");
        }

    }
}
