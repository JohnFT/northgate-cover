package com.northgate.insurance.quotation.internal.application.commands.createquote;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.quotation.internal.application.mappers.QuoteAuditEventMapper;
import com.northgate.insurance.quotation.internal.application.ports.QuoteRepositoryInterface;
import com.northgate.insurance.quotation.internal.domain.aggregates.Quote;
import com.northgate.insurance.quotation.internal.domain.aggregates.QuoteIntegrationEventMapper;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteValidity;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import jakarta.transaction.Transactional;

public class CreateQuoteCommandHandler {
        private final AuthorizationServiceInterface authorizationService;
        private final RatingServiceInterface ratingService;
        private final MarketConfigurationProviderInterface marketProvider;
        private final QuoteRepositoryInterface quoteRepository;
        private final EventProcessorInterface eventProcessor;
        private final QuoteAuditEventMapper auditEventMapper;
        private final QuoteIntegrationEventMapper integrationEventMapper;
        private final Clock clock;

        public CreateQuoteCommandHandler(AuthorizationServiceInterface authorizationService,
                        RatingServiceInterface ratingService,
                        MarketConfigurationProviderInterface marketProvider,
                        QuoteRepositoryInterface quoteRepository,
                        EventProcessorInterface eventProcessor,
                        QuoteAuditEventMapper auditEventMapper,
                        QuoteIntegrationEventMapper integrationEventMapper,
                        Clock clock) {

                this.authorizationService = Objects.requireNonNull(authorizationService);

                this.ratingService = Objects.requireNonNull(ratingService);

                this.marketProvider = Objects.requireNonNull(marketProvider);

                this.quoteRepository = Objects.requireNonNull(quoteRepository);

                this.eventProcessor = Objects.requireNonNull(eventProcessor);

                this.auditEventMapper = Objects.requireNonNull(auditEventMapper);

                this.integrationEventMapper = Objects.requireNonNull(integrationEventMapper);

                this.clock = Objects.requireNonNull(clock);
        }

        @Transactional
        public CreateQuoteResult handle(
                        CreateQuoteCommand command,
                        EventProcessingContext context) {
                Objects.requireNonNull(command);
                Objects.requireNonNull(context);

                // 1. Authorization
                authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.QUOTE_CREATE);

                // 2. Capture current time
                Instant now = clock.instant();

                LocalDate today = LocalDate.ofInstant(
                                now,
                                clock.getZone());

                // 3. Retrieve market configuration
                var marketConfiguration = marketProvider.getConfiguration();

                // 4. Create value objects
                var businessInformation = new BusinessInformation(
                                command.businessName(),
                                command.businessType());

                var rawInsuredValue = command.insuredValue();

                if (rawInsuredValue.compareTo(
                                marketConfiguration.minimumInsuredValue()) < 0
                                || rawInsuredValue.compareTo(
                                                marketConfiguration.maximumInsuredValue()) > 0) {

                        throw new BusinessException(
                                        ErrorCode.INVALID_INSURED_VALUE,
                                        "Insured value is outside market limits",
                                        Map.of(
                                                        "minimum", marketConfiguration.minimumInsuredValue(),
                                                        "maximum", marketConfiguration.maximumInsuredValue(),
                                                        "currency", marketConfiguration.currency().getCurrencyCode()));
                }

                var insuredValue = InsuredValue.of(
                                rawInsuredValue,
                                marketConfiguration.currency());

                // 5. Calculate annual premium
                var annualPremium = ratingService.calculatePremium(
                                command.businessType(),
                                insuredValue,
                                marketConfiguration);

                // 6. Create quote validity
                var validity = command.validityDuration() == null
                                ? QuoteValidity.create(now)
                                : QuoteValidity.create(
                                                now,
                                                command.validityDuration());

                // 7. Create aggregate
                var quote = Quote.create(
                                businessInformation,
                                insuredValue,
                                annualPremium,
                                command.startDate(),
                                validity,
                                marketConfiguration,
                                today,
                                now,
                                command.performedBy(),
                                command.reason());

                // 8. Persist aggregate
                quoteRepository.save(quote);

                // 9. Process domain events
                eventProcessor.process(
                                quote.pullDomainEvents(),
                                context,
                                auditEventMapper,
                                integrationEventMapper);

                // 10. Return command result
                return new CreateQuoteResult(
                                quote.getId().value(),
                                quote.getVersion());
        }
}
