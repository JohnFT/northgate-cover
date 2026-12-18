package com.northgate.insurance.quotation.internal.application.services;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.quotation.api.interfaces.QuotationServiceInterface;
import com.northgate.insurance.quotation.api.models.QuoteInformation;
import com.northgate.insurance.quotation.api.models.QuoteIssuanceRequest;
import com.northgate.insurance.quotation.internal.application.exceptions.QuoteNotFoundException;
import com.northgate.insurance.quotation.internal.application.mappers.QuoteAuditEventMapper;
import com.northgate.insurance.quotation.internal.application.ports.QuoteRepositoryInterface;
import com.northgate.insurance.quotation.internal.domain.aggregates.Quote;
import com.northgate.insurance.quotation.internal.domain.aggregates.QuoteIntegrationEventMapper;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;

public class QuotationService implements QuotationServiceInterface {
    private final AuthorizationServiceInterface authorizationService;
    private final QuoteRepositoryInterface quoteRepository;
    private final EventProcessorInterface eventProcessor;
    private final QuoteAuditEventMapper auditEventMapper;
    private final QuoteIntegrationEventMapper integrationEventMapper;
    private final Clock clock;

    public QuotationService(AuthorizationServiceInterface authorizationService,
            QuoteRepositoryInterface quoteRepository,
            EventProcessorInterface eventProcessor, QuoteAuditEventMapper auditEventMapper,
            QuoteIntegrationEventMapper integrationEventMapper, Clock clock) {
        this.authorizationService = authorizationService;
        this.quoteRepository = quoteRepository;
        this.eventProcessor = eventProcessor;
        this.auditEventMapper = auditEventMapper;
        this.integrationEventMapper = integrationEventMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public QuoteInformation getQuoteForIssuance(UUID quoteId) {
        Objects.requireNonNull(quoteId);

        Quote quote = findQuote(quoteId);

        Instant now = clock.instant();

        LocalDate today = LocalDate.ofInstant(now, clock.getZone());

        quote.validateIssuance(now, today);

        return toInformation(quote);
    }

    @Override
    public void markAsIssued(QuoteIssuanceRequest request, EventProcessingContext context) {
        Objects.requireNonNull(request);
        Objects.requireNonNull(context);

        authorizationService.requirePermission(request.performedBy(), Permission.POLICY_ISSUE);
        Quote quote = findQuote(request.quoteId());

        validateVersion(quote, request.expectedVersion());

        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, clock.getZone());

        quote.markAsIssued(request.policyId(), now, today, request.performedBy(), request.reason());

        quoteRepository.save(quote);

        eventProcessor.process(
                quote.pullDomainEvents(),
                context,
                auditEventMapper,
                integrationEventMapper);
    }

    private Quote findQuote(UUID id) {

        QuoteId quoteId = new QuoteId(id);

        return quoteRepository.findById(quoteId)
                .orElseThrow(
                        () -> new QuoteNotFoundException(quoteId));
    }

    private QuoteInformation toInformation(Quote quote) {

        return new QuoteInformation(
                quote.getId().value(),
                quote.getBusinessInformation().name(),
                quote.getBusinessInformation().businessType(),
                quote.getInsuredValue(),
                quote.getAnnualPremium(),
                quote.getStartDate(),
                quote.getValidity().createdAt(),
                quote.getValidity().expiredAt(),
                quote.getMarketConfiguration().id(),
                quote.getVersion());
    }

    private void validateVersion(
            Quote quote,
            long expectedVersion) {

        if (quote.getVersion() != expectedVersion) {

            throw new ConcurrentModificationException(
                    "Quote has been modified: "
                            + quote.getId().value());
        }
    }

}
