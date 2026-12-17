package com.northgate.insurance.policy.internal.application.commands.withdraw;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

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
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public class WithdrawCancellationCommandHandler {

    private final AuthorizationServiceInterface authorizationService;

    private final PolicyRepositoryInterface policyRepository;

    private final PremiumMovementService premiumMovementService;

    private final PremiumReconciliationService premiumReconciliationService;

    private final LedgerServiceInterface ledgerService;

    private final EventProcessorInterface eventProcessor;

    private final PolicyAuditEventMapper auditEventMapper;

    private final PolicyIntegrationEventMapper integrationEventMapper;

    private final Clock clock;

    public WithdrawCancellationCommandHandler(
            AuthorizationServiceInterface authorizationService,
            PolicyRepositoryInterface policyRepository,
            PremiumMovementService premiumMovementService,
            PremiumReconciliationService premiumReconciliationService,
            LedgerServiceInterface ledgerService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        this.authorizationService = authorizationService;
        this.policyRepository = policyRepository;
        this.premiumMovementService = premiumMovementService;
        this.premiumReconciliationService = premiumReconciliationService;
        this.ledgerService = ledgerService;
        this.eventProcessor = eventProcessor;
        this.auditEventMapper = auditEventMapper;
        this.integrationEventMapper = integrationEventMapper;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public WithdrawCancellationResult handle(
            WithdrawCancellationCommand command,
            EventProcessingContext context) {

        // 1. Authorize operation

        authorizationService.requirePermission(
                command.performedBy(),
                Permission.POLICY_WITHDRAW_CANCELLATION);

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

        // 4. Withdraw scheduled cancellation

        var cancellation = policy.withdrawCancellation(
                command.performedBy(),
                command.reason(),
                today,
                now);

        // 5. Persist aggregate and cancellation withdrawal

        policyRepository.save(policy);

        // 6. Register exact cancellation reversal

        var primaryMovement = premiumMovementService.registerCancellationReversal(
                policy,
                cancellation,
                command.performedBy(),
                command.reason(),
                now);

        List<MovementInformation> registeredMovements = new ArrayList<>();

        registeredMovements.add(primaryMovement);

        // 7. Calculate reconciliation adjustments

        var adjustments = premiumReconciliationService.reconcile(
                policy,
                command.performedBy(),
                command.reason(),
                now);

        // 8. Register reconciliation adjustments

        if (!adjustments.isEmpty()) {

            registeredMovements.addAll(
                    ledgerService.registerAll(adjustments));
        }

        // 9. Collect contractual and financial events

        List<DomainEventInterface> events = new ArrayList<>(policy.pullDomainEvents());

        events.add(
                PolicyPremiumMovementsRegistered.create(
                        policy.getId().value(),
                        policy.getVersion(),
                        now,
                        command.performedBy(),
                        command.reason(),
                        registeredMovements));

        // 10. Persist audit and integration events

        eventProcessor.process(
                events,
                context,
                auditEventMapper,
                integrationEventMapper);

        // 11. Calculate total financial impact

        var financialImpact = registeredMovements.stream()
                .map(movement -> movement.amount().amount())
                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add);

        // 12. Return command result

        return new WithdrawCancellationResult(
                policy.getId().value(),
                cancellation.getId().value(),
                policy.getVersion(),
                cancellation.getEffectiveDate(),
                policy.getStatus(today).name(),
                primaryMovement.amount().amount(),
                financialImpact,
                primaryMovement.amount()
                        .currency()
                        .getCurrencyCode());
    }
}