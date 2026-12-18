package com.northgate.insurance.policy.internal.domain.services;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.ledger.api.models.MovementType;
import com.northgate.insurance.ledger.api.models.RegisterMovementRequest;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.models.ExpectedEndorsementPremium;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

public class PremiumReconciliationService {

    private final PremiumTimelineService timelineService;
    private final LedgerServiceInterface ledgerService;

    public PremiumReconciliationService(
            PremiumTimelineService timelineService,
            LedgerServiceInterface ledgerService) {

        this.timelineService = Objects.requireNonNull(timelineService);

        this.ledgerService = Objects.requireNonNull(ledgerService);
    }

    private Map<Long, MovementInformation> indexOriginalEndorsements(
            List<MovementInformation> movements) {

        return movements.stream()
                .filter(movement -> movement.type() == MovementType.ENDORSEMENT)
                .collect(Collectors.toMap(
                        MovementInformation::policyVersionNumber,
                        Function.identity()));
    }

    private Map<UUID, Money> indexRecordedAdjustments(
            List<MovementInformation> movements) {

        return movements.stream()
                .filter(MovementInformation::isAdjustment)
                .collect(Collectors.toMap(
                        MovementInformation::relatedMovementId,
                        MovementInformation::amount,
                        Money::add));
    }

    private Money calculateRecordedAmount(
            MovementInformation originalMovement,
            Map<UUID, Money> recordedAdjustments) {

        Money adjustments = recordedAdjustments.getOrDefault(
                originalMovement.movementId(),
                Money.zero(originalMovement.amount().currency()));

        return originalMovement.amount()
                .add(adjustments);
    }

    private RegisterMovementRequest buildAdjustmentRequest(
            Policy policy,
            ExpectedEndorsementPremium expected,
            MovementInformation originalMovement,
            Money adjustmentAmount,
            UserId performedBy,
            String reason,
            Instant now) {

        return new RegisterMovementRequest(
                policy.getId().value(),
                MovementType.ADJUSTMENT,
                adjustmentAmount,
                expected.effectiveDate(),
                now,
                performedBy,
                reason,
                expected.policyVersionNumber(),
                null,
                originalMovement.movementId(),
                policy.getVersion());
    }

    public List<RegisterMovementRequest> reconcile(
            Policy policy,
            UserId performedBy,
            String reason,
            Instant now) {

        return reconcile(policy, performedBy, reason, now, 0);
    }

    // The proposed version has no ledger entry yet. Its primary amount is counted separately.
    public List<RegisterMovementRequest> reconcile(
            Policy policy, UserId performedBy, String reason, Instant now, long proposedVersion) {
        Objects.requireNonNull(policy);
        Objects.requireNonNull(performedBy);
        Objects.requireNonNull(reason);
        Objects.requireNonNull(now);

        if (reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reconciliation reason is required");
        }

        List<ExpectedEndorsementPremium> expectedEndorsements = timelineService.calculateExpectedEndorsements(policy);

        List<MovementInformation> recordedMovements = ledgerService.findByPolicyId(
                policy.getId().value());

        Map<Long, MovementInformation> originalEndorsements = indexOriginalEndorsements(recordedMovements);

        Map<UUID, Money> recordedAdjustments = indexRecordedAdjustments(recordedMovements);

        List<RegisterMovementRequest> adjustments = new ArrayList<>();

        for (ExpectedEndorsementPremium expected : expectedEndorsements) {

            if (expected.policyVersionNumber() == proposedVersion) continue;
            MovementInformation originalMovement = originalEndorsements.get(
                    expected.policyVersionNumber());

            if (originalMovement == null) {
                throw new BusinessException(
                        ErrorCode.PREMIUM_RECONCILIATION_FAILED,
                        "Original endorsement movement not found "
                                + "for policy version: "
                                + expected.policyVersionNumber());
            }

            Money recordedAmount = calculateRecordedAmount(
                    originalMovement,
                    recordedAdjustments);

            Money adjustmentAmount = expected.expectedAmount()
                    .subtract(recordedAmount);

            if (adjustmentAmount.isZero()) {
                continue;
            }

            adjustments.add(
                    buildAdjustmentRequest(
                            policy,
                            expected,
                            originalMovement,
                            adjustmentAmount,
                            performedBy,
                            reason,
                            now));
        }

        return List.copyOf(adjustments);
    }

}