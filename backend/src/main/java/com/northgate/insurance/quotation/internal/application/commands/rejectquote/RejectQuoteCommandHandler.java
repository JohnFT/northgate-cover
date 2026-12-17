package com.northgate.insurance.quotation.internal.application.commands.rejectquote;

import java.time.Clock;
import java.util.Objects;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.quotation.internal.application.exceptions.QuoteNotFoundException;
import com.northgate.insurance.quotation.internal.application.mappers.QuoteAuditEventMapper;
import com.northgate.insurance.quotation.internal.application.ports.QuoteRepositoryInterface;
import com.northgate.insurance.quotation.internal.domain.aggregates.QuoteIntegrationEventMapper;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;

import jakarta.transaction.Transactional;

public class RejectQuoteCommandHandler {

    private final AuthorizationServiceInterface authorizationService;
    private final QuoteRepositoryInterface quoteRepository;
    private final EventProcessorInterface eventProcessor;
    private final QuoteAuditEventMapper auditEventMapper;
    private final QuoteIntegrationEventMapper integrationEventMapper;
    private final Clock clock;

    public RejectQuoteCommandHandler(
            AuthorizationServiceInterface authorizationService,
            QuoteRepositoryInterface quoteRepository,
            EventProcessorInterface eventProcessor,
            QuoteAuditEventMapper auditEventMapper,
            QuoteIntegrationEventMapper integrationEventMapper,
            Clock clock) {
        this.authorizationService = Objects.requireNonNull(authorizationService);

        this.quoteRepository = Objects.requireNonNull(quoteRepository);

        this.eventProcessor = Objects.requireNonNull(eventProcessor);

        this.auditEventMapper = Objects.requireNonNull(auditEventMapper);

        this.integrationEventMapper = Objects.requireNonNull(integrationEventMapper);

        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional
    public RejectQuoteResult handle(
            RejectQuoteCommand command,
            EventProcessingContext context) {
        Objects.requireNonNull(command);
        Objects.requireNonNull(context);

        // 1. Authorization
        authorizationService.requirePermission(
                command.performedBy(),
                Permission.QUOTE_REJECT);

        // 2. Retrieve aggregate
        var quote = quoteRepository.findById(command.quoteId())
                .orElseThrow(() -> new QuoteNotFoundException(command.quoteId()));

        // 3. Execute domain operation
        quote.reject(
                clock.instant(),
                command.performedBy(),
                command.reason());

        // 4. Persist aggregate
        quoteRepository.save(quote);

        // 5. Process domain events
        eventProcessor.process(
                quote.pullDomainEvents(),
                context,
                auditEventMapper,
                integrationEventMapper);

        // 6. Return result
        return new RejectQuoteResult(
                quote.getId().value(),
                quote.getVersion());
    }
}