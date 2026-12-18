package com.northgate.insurance.policy.internal.application.services;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.ledger.api.models.MovementType;
import com.northgate.insurance.ledger.api.models.RegisterMovementRequest;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.models.ExpectedEndorsementPremium;
import com.northgate.insurance.policy.internal.domain.services.PremiumTimelineService;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

public class PremiumMovementService {

    private final PremiumTimelineService timelineService;
    private final LedgerServiceInterface ledgerService;

    public PremiumMovementService(
            PremiumTimelineService timelineService,
            LedgerServiceInterface ledgerService) {

        this.timelineService = Objects.requireNonNull(timelineService);

        this.ledgerService = Objects.requireNonNull(ledgerService);
    }

    public MovementInformation registerIssuance(
            Policy policy,
            UserId performedBy,
            String reason,
            Instant now) {

        PolicyVersion initialVersion = policy.getInitialVersion();

        RegisterMovementRequest request = new RegisterMovementRequest(
                policy.getId().value(),
                MovementType.ISSUE,
                initialVersion.annualPremium(),
                initialVersion.effectiveDate(),
                now,
                performedBy,
                reason,
                initialVersion.versionNumber(),
                null,
                null,
                policy.getVersion());

        return ledgerService.register(request);
    }

    public ExpectedEndorsementPremium findExpectedEndorsement(
            Policy policy,
            long versionNumber) {

        return timelineService
                .calculateExpectedEndorsements(policy)
                .stream()
                .filter(expected -> expected.policyVersionNumber() == versionNumber)
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.PREMIUM_RECONCILIATION_FAILED,
                        "Expected endorsement not found for version: "
                                + versionNumber));
    }

    public MovementInformation registerEndorsement(
            Policy policy,
            PolicyVersion policyVersion,
            UserId performedBy,
            String reason,
            Instant now) {

        ExpectedEndorsementPremium expected = findExpectedEndorsement(
                policy,
                policyVersion.versionNumber());

        if (expected.excludedByCancellation()) {

            throw new BusinessException(
                    ErrorCode.INVALID_PREMIUM_MOVEMENT,
                    "Cannot register an endorsement "
                            + "excluded by cancellation");
        }

        RegisterMovementRequest request = new RegisterMovementRequest(
                policy.getId().value(),
                MovementType.ENDORSEMENT,
                expected.expectedAmount(),
                expected.effectiveDate(),
                now,
                performedBy,
                reason,
                expected.policyVersionNumber(),
                null,
                null,
                policy.getVersion());

        return ledgerService.register(request);
    }

    public Money cancellationPremium(Policy policy, java.time.LocalDate date) {
        return timelineService.getAnnualPremiumBeforeCancellation(policy, date);
    }

    public Money cancellationRefund(Policy policy, java.time.LocalDate date) {
        return timelineService.calculateExpectedCancellationRefund(policy, date);
    }

    public MovementInformation registerCancellation(
            Policy policy,
            CancellationRequest cancellation,
            UserId performedBy,
            String reason,
            Instant now) {

        Money refund = cancellationRefund(
                policy,
                cancellation.getEffectiveDate());

        RegisterMovementRequest request = new RegisterMovementRequest(
                policy.getId().value(),
                MovementType.CANCELLATION,
                refund,
                cancellation.getEffectiveDate(),
                now,
                performedBy,
                reason,
                null,
                cancellation.getId().value(),
                null,
                policy.getVersion());

        return ledgerService.register(request);
    }

    private MovementInformation findOriginalCancellation(
            Policy policy,
            CancellationRequest cancellation) {

        List<MovementInformation> movements = ledgerService.findByPolicyId(
                policy.getId().value());

        return movements.stream()
                .filter(movement -> movement.type() == MovementType.CANCELLATION)
                .filter(movement -> cancellation.getId().value()
                        .equals(movement.cancellationId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.PREMIUM_MOVEMENT_NOT_FOUND,
                        "Original cancellation movement not found: "
                                + cancellation.getId().value()));
    }

    public MovementInformation registerCancellationReversal(
            Policy policy,
            CancellationRequest cancellation,
            UserId performedBy,
            String reason,
            Instant now) {

        MovementInformation originalMovement = findOriginalCancellation(
                policy,
                cancellation);

        Money reversalAmount = originalMovement.amount().negate();

        RegisterMovementRequest request = new RegisterMovementRequest(
                policy.getId().value(),
                MovementType.CANCELLATION_REVERSAL,
                reversalAmount,
                originalMovement.effectiveDate(),
                now,
                performedBy,
                reason,
                null,
                cancellation.getId().value(),
                originalMovement.movementId(),
                policy.getVersion());

        return ledgerService.register(request);
    }
    public MovementInformation registerEndorsementReversal(
            Policy policy,
            com.northgate.insurance.policy.internal.domain.entities.PolicyVersion endorsement,
            UserId performedBy,
            String reason,
            Instant now) {

        MovementInformation originalMovement = ledgerService.findByPolicyId(policy.getId().value()).stream()
                .filter(m -> m.type() == MovementType.ENDORSEMENT && m.policyVersionNumber() == endorsement.versionNumber())
                .findFirst().orElseThrow();

        Money reversalAmount = originalMovement.amount().negate();

        RegisterMovementRequest request = new RegisterMovementRequest(
                policy.getId().value(),
                MovementType.ENDORSEMENT_REVERSAL,
                reversalAmount,
                originalMovement.effectiveDate(),
                now,
                performedBy,
                reason,
                endorsement.versionNumber(),
                null,
                originalMovement.movementId(),
                policy.getVersion());

        return ledgerService.register(request);
    }
}