package com.northgate.insurance.policy.internal.application.commands.endorse;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.PremiumBreakdown;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.policy.internal.application.events.PolicyAuditEventMapper;
import com.northgate.insurance.policy.internal.application.events.PolicyIntegrationEventMapper;
import com.northgate.insurance.policy.internal.application.events.PolicyPremiumMovementsRegistered;
import com.northgate.insurance.policy.internal.application.exceptions.PolicyNotFoundException;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.application.services.PremiumMovementService;
import com.northgate.insurance.policy.internal.domain.services.PremiumReconciliationService;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public class EndorsePolicyCommandHandler {

    private final AuthorizationServiceInterface authorizationService;

    private final PolicyRepositoryInterface policyRepository;

    private final RatingServiceInterface ratingService;

    private final PremiumMovementService premiumMovementService;

    private final PremiumReconciliationService premiumReconciliationService;

    private final LedgerServiceInterface ledgerService;

    private final EventProcessorInterface eventProcessor;

    private final PolicyAuditEventMapper auditEventMapper;

    private final PolicyIntegrationEventMapper integrationEventMapper;

    private final Clock clock;

    public EndorsePolicyCommandHandler(
            AuthorizationServiceInterface authorizationService,
            PolicyRepositoryInterface policyRepository,
            RatingServiceInterface ratingService,
            PremiumMovementService premiumMovementService,
            PremiumReconciliationService premiumReconciliationService,
            LedgerServiceInterface ledgerService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        this.authorizationService = authorizationService;
        this.policyRepository = policyRepository;
        this.ratingService = ratingService;
        this.premiumMovementService = premiumMovementService;
        this.premiumReconciliationService = premiumReconciliationService;
        this.ledgerService = ledgerService;
        this.eventProcessor = eventProcessor;
        this.auditEventMapper = auditEventMapper;
        this.integrationEventMapper = integrationEventMapper;
        this.clock = clock;
    }

    private record Prepared(Policy policy, Instant now, LocalDate today, InsuredValue insuredValue, PremiumBreakdown price) {}

    private Prepared prepare(EndorsePolicyCommand command) {
        // 1. Authorize operation

        authorizationService.requirePermission(
                command.performedBy(),
                Permission.POLICY_ENDORSE);

        // 2. Capture operation time

        var now = clock.instant()
                .truncatedTo(ChronoUnit.MICROS);

        var today = LocalDate.ofInstant(
                now,
                clock.getZone());

        // 3. Retrieve policy aggregate

        var policy = policyRepository.findById(
                PolicyId.of(command.policyId().toString()))
                .orElseThrow(() -> new PolicyNotFoundException(
                        command.policyId()));

        // 4. Reject ineligible endorsements before rating

        policy.validateEndorsement(
                command.effectiveDate(),
                today);

        // 5. Retrieve historical market configuration

        var marketConfiguration = policy.getMarketConfiguration();

        // 6. Validate raw insured value before rounding

        if (command.insuredValue().compareTo(
                marketConfiguration.minimumInsuredValue()) < 0

                || command.insuredValue().compareTo(
                        marketConfiguration.maximumInsuredValue()) > 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value is outside market limits",
                    Map.of(
                            "minimum", marketConfiguration.minimumInsuredValue(),
                            "maximum", marketConfiguration.maximumInsuredValue(),
                            "currency", marketConfiguration.currency().getCurrencyCode()));
        }

        // 7. Create insured value

        var insuredValue = InsuredValue.of(
                command.insuredValue(),
                marketConfiguration.currency());

        // 8. Calculate new annual premium

        var price = ratingService.calculatePremiumBreakdown(
                policy.getBusinessInformation().businessType(),
                insuredValue,
                marketConfiguration);

        return new Prepared(policy, now, today, insuredValue, price);
    }

    public record EndorsementBreakdown(BigDecimal insuredValue, BigDecimal basePremium,
            BigDecimal riskLoading, boolean riskLoadingApplied, BigDecimal minimumPremiumAdjustment,
            BigDecimal annualPremium) {
        static EndorsementBreakdown of(InsuredValue value, PremiumBreakdown price) {
            return new EndorsementBreakdown(value.amount(), price.basePremium(), price.riskLoading(),
                    price.riskLoadingApplied(), price.minimumPremiumAdjustment(), price.annualPremium().amount());
        }
    }

    public record Simulation(UUID policyId, BigDecimal currentInsuredValue, BigDecimal newInsuredValue,
            BigDecimal currentAnnualPremium, BigDecimal newAnnualPremium,
            LocalDate effectiveDate, LocalDate termStart, LocalDate termEnd, long termDays,
            long remainingDays, BigDecimal financialImpact, String currency,
            BusinessType businessType, BigDecimal ratePerMille, BigDecimal minimumPremium,
            BigDecimal riskLoadingThreshold, BigDecimal riskLoadingFactor,
            EndorsementBreakdown currentBreakdown, EndorsementBreakdown newBreakdown,
            BigDecimal annualPremiumDifference) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Simulation simulate(EndorsePolicyCommand command) {
        var input = prepare(command);
        var policy = input.policy();
        var term = policy.getPolicyTerm();
        var date = command.effectiveDate();
        var current = policy.getVersionAt(date).orElseThrow();
        var proposed = policy.previewEndorsement(input.insuredValue(), input.price().annualPremium(), date,
                command.performedBy(), input.today(), input.now());
        long version = proposed.getLatestVersion().versionNumber();
        var primary = premiumMovementService.findExpectedEndorsement(proposed, version);
        var impact = premiumReconciliationService.reconcile(proposed, command.performedBy(),
                command.reason(), input.now(), version).stream()
                .map(request -> request.amount().amount())
                .reduce(primary.expectedAmount().amount(), BigDecimal::add);
        var market = policy.getMarketConfiguration();
        var type = policy.getBusinessInformation().businessType();
        var previous = ratingService.calculatePremiumBreakdown(type, current.insuredValue(), market);
        return new Simulation(command.policyId(), current.insuredValue().amount(), input.insuredValue().amount(),
                current.annualPremium().amount(), input.price().annualPremium().amount(),
                date, term.startDate(), term.endDate(), term.totalDays(), term.remainingDays(date),
                impact, market.currency().getCurrencyCode(), type, market.rateFor(type), market.minimumPremium(),
                market.riskLoadingThreshold(), market.riskLoadingFactor(),
                EndorsementBreakdown.of(current.insuredValue(), previous),
                EndorsementBreakdown.of(input.insuredValue(), input.price()),
                input.price().annualPremium().amount().subtract(current.annualPremium().amount()));
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public EndorsePolicyResult handle(
            EndorsePolicyCommand command,
            EventProcessingContext context) {

        var input = prepare(command);
        var policy = input.policy();
        var now = input.now();
        var today = input.today();
        var insuredValue = input.insuredValue();
        var annualPremium = input.price().annualPremium();
        // 9. Apply endorsement

        var policyVersion = policy.endorse(
                insuredValue,
                annualPremium,
                command.effectiveDate(),
                command.performedBy(),
                command.reason(),
                today,
                now);

        // 10. Persist aggregate and contractual version

        policyRepository.save(policy);

        // 11. Register primary financial movement

        var primaryMovement = premiumMovementService.registerEndorsement(
                policy,
                policyVersion,
                command.performedBy(),
                command.reason(),
                now);

        List<MovementInformation> registeredMovements = new ArrayList<>();

        registeredMovements.add(primaryMovement);

        // 12. Calculate reconciliation adjustments

        var adjustments = premiumReconciliationService.reconcile(
                policy,
                command.performedBy(),
                command.reason(),
                now);

        // 13. Register reconciliation adjustments

        if (!adjustments.isEmpty()) {

            registeredMovements.addAll(
                    ledgerService.registerAll(adjustments));
        }

        // 14. Collect contractual and financial events

        List<DomainEventInterface> events = new ArrayList<>(policy.pullDomainEvents());

        events.add(
                PolicyPremiumMovementsRegistered.create(
                        policy.getId().value(),
                        policy.getVersion(),
                        now,
                        command.performedBy(),
                        command.reason(),
                        registeredMovements));

        // 15. Persist audit and integration events

        eventProcessor.process(
                events,
                context,
                auditEventMapper,
                integrationEventMapper);

        // 16. Calculate total operation impact

        var financialImpact = registeredMovements.stream()
                .map(movement -> movement.amount().amount())
                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add);

        // 17. Return command result

        return new EndorsePolicyResult(
                policy.getId().value(),
                policyVersion.versionNumber(),
                policy.getVersion(),
                policyVersion.effectiveDate(),
                policyVersion.annualPremium().amount(),
                financialImpact,
                policyVersion.annualPremium()
                        .currency()
                        .getCurrencyCode());
    }
}