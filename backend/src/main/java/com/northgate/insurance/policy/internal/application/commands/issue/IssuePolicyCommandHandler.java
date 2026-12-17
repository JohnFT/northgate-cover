package com.northgate.insurance.policy.internal.application.commands.issue;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.policy.internal.application.events.PolicyAuditEventMapper;
import com.northgate.insurance.policy.internal.application.events.PolicyIntegrationEventMapper;
import com.northgate.insurance.policy.internal.application.events.PolicyPremiumMovementsRegistered;
import com.northgate.insurance.policy.internal.application.ports.PolicyNumberGeneratorInterface;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.application.services.PremiumMovementService;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.valuobjects.BusinessInformation;
import com.northgate.insurance.quotation.api.interfaces.QuotationServiceInterface;
import com.northgate.insurance.quotation.api.models.QuoteIssuanceRequest;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public class IssuePolicyCommandHandler {

    private final AuthorizationServiceInterface authorizationService;

    private final QuotationServiceInterface quotationService;

    private final MarketConfigurationProviderInterface marketConfigurationProvider;

    private final PolicyNumberGeneratorInterface policyNumberGenerator;

    private final PolicyRepositoryInterface policyRepository;

    private final PremiumMovementService premiumMovementService;

    private final EventProcessorInterface eventProcessor;

    private final PolicyAuditEventMapper auditEventMapper;

    private final PolicyIntegrationEventMapper integrationEventMapper;

    private final Clock clock;

    public IssuePolicyCommandHandler(
            AuthorizationServiceInterface authorizationService,
            QuotationServiceInterface quotationService,
            MarketConfigurationProviderInterface marketConfigurationProvider,
            PolicyNumberGeneratorInterface policyNumberGenerator,
            PolicyRepositoryInterface policyRepository,
            PremiumMovementService premiumMovementService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        this.authorizationService = authorizationService;
        this.quotationService = quotationService;
        this.marketConfigurationProvider = marketConfigurationProvider;
        this.policyNumberGenerator = policyNumberGenerator;
        this.policyRepository = policyRepository;
        this.premiumMovementService = premiumMovementService;
        this.eventProcessor = eventProcessor;
        this.auditEventMapper = auditEventMapper;
        this.integrationEventMapper = integrationEventMapper;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public IssuePolicyResult handle(
            IssuePolicyCommand command,
            EventProcessingContext context) {

        // 1. Authorize the operation

        authorizationService.requirePermission(
                command.performedBy(),
                Permission.POLICY_ISSUE);

        // 2. Capture operation time

        var now = clock.instant()
                .truncatedTo(ChronoUnit.MICROS);

        var today = LocalDate.ofInstant(
                now,
                clock.getZone());

        // 3. Enforce a single policy per quotation

        if (policyRepository.existsByQuoteId(command.quoteId())) {

            throw new BusinessException(
                    ErrorCode.POLICY_ALREADY_EXISTS,
                    "A policy has already been issued for this quotation");
        }

        // 4. Retrieve and validate quotation

        var quote = quotationService.getQuoteForIssuance(
                command.quoteId());

        // 5. Retrieve historical market configuration

        var marketConfiguration = marketConfigurationProvider.getConfiguration(
                quote.marketConfigurationId());

        // 6. Generate policy number

        var policyNumber = policyNumberGenerator.generate(today);

        // 7. Create policy aggregate

        var policy = Policy.issue(
                policyNumber,
                quote.quoteId(),
                new BusinessInformation(
                        quote.businessName(),
                        quote.businessType()),
                quote.insuredValue(),
                quote.annualPremium(),
                quote.startDate(),
                command.performedBy(),
                marketConfiguration,
                command.reason(),
                today,
                now);

        // 8. Persist policy aggregate

        policyRepository.save(policy);

        // 9. Register initial premium movement

        var movement = premiumMovementService.registerIssuance(
                policy,
                command.performedBy(),
                command.reason(),
                now);

        // 10. Mark quotation as issued

        quotationService.markAsIssued(
                new QuoteIssuanceRequest(
                        quote.quoteId(),
                        policy.getId().value(),
                        quote.aggregateVersion(),
                        command.performedBy(),
                        command.reason()),
                context);

        // 11. Collect contractual and financial events

        List<DomainEventInterface> events = new ArrayList<>(policy.pullDomainEvents());

        events.add(
                PolicyPremiumMovementsRegistered.create(
                        policy.getId().value(),
                        policy.getVersion(),
                        now,
                        command.performedBy(),
                        command.reason(),
                        List.of(movement)));

        // 12. Persist audit and outbox events

        eventProcessor.process(
                events,
                context,
                auditEventMapper,
                integrationEventMapper);

        // 13. Return command result

        return new IssuePolicyResult(
                policy.getId().value(),
                policy.getPolicyNumber().toString(),
                policy.getQuoteId(),
                policy.getVersion());
    }
}