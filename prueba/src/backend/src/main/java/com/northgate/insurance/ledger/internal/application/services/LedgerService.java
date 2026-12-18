package com.northgate.insurance.ledger.internal.application.services;

import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.ledger.api.models.MovementType;
import com.northgate.insurance.ledger.api.models.RegisterMovementRequest;
import com.northgate.insurance.ledger.internal.application.ports.PremiumMovementRepositoryInterface;
import com.northgate.insurance.ledger.internal.domain.entities.PremiumMovement;
import com.northgate.insurance.ledger.internal.domain.valueobjects.MovementId;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class LedgerService implements LedgerServiceInterface {

    private final PremiumMovementRepositoryInterface repository;

    public LedgerService(
            PremiumMovementRepositoryInterface repository) {

        this.repository = Objects.requireNonNull(repository);
    }

    private PremiumMovement toDomain(
            RegisterMovementRequest request) {

        MovementId relatedMovementId = request.relatedMovementId() == null
                ? null
                : new MovementId(request.relatedMovementId());

        return PremiumMovement.create(
                request.policyId(),
                request.type(),
                request.amount(),
                request.effectiveDate(),
                request.createdAt(),
                request.performedBy(),
                request.reason(),
                request.policyVersionNumber(),
                request.cancellationId(),
                relatedMovementId,
                request.aggregateVersion());
    }

    private MovementInformation toInformation(
            PremiumMovement movement) {

        UUID relatedMovementId = movement.relatedMovementId() == null
                ? null
                : movement.relatedMovementId().value();

        return new MovementInformation(
                movement.id().value(),
                movement.policyId(),
                movement.type(),
                movement.amount(),
                movement.effectiveDate(),
                movement.createdAt(),
                movement.performedBy(),
                movement.reason(),
                movement.policyVersionNumber(),
                movement.cancellationId(),
                relatedMovementId,
                movement.aggregateVersion());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public MovementInformation register(
            RegisterMovementRequest request) {

        Objects.requireNonNull(request);

        return registerAll(List.of(request))
                .getFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<MovementInformation> registerAll(
            List<RegisterMovementRequest> requests) {

        Objects.requireNonNull(requests);

        List<RegisterMovementRequest> validatedRequests = List.copyOf(requests);

        if (validatedRequests.isEmpty()) {
            return List.of();
        }

        Map<UUID, List<PremiumMovement>> histories = new HashMap<>();

        List<PremiumMovement> newMovements = new ArrayList<>();

        for (RegisterMovementRequest request : validatedRequests) {

            PremiumMovement movement = toDomain(request);

            List<PremiumMovement> history = histories.computeIfAbsent(
                    movement.policyId(),
                    policyId -> new ArrayList<>(
                            repository.findByPolicyId(policyId)));

            validateMovement(movement, history);

            history.add(movement);

            newMovements.add(movement);
        }

        repository.appendAll(newMovements);

        return newMovements.stream()
                .map(this::toInformation)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MovementInformation> findById(
            UUID movementId) {

        Objects.requireNonNull(movementId);

        return repository.findById(new MovementId(movementId))
                .map(this::toInformation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MovementInformation> findByPolicyId(
            UUID policyId) {

        Objects.requireNonNull(policyId);

        return repository.findByPolicyId(policyId)
                .stream()
                .map(this::toInformation)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Money getNetPremium(
            UUID policyId,
            Currency currency) {

        Objects.requireNonNull(policyId);
        Objects.requireNonNull(currency);

        return repository.findByPolicyId(policyId)
                .stream()
                .map(PremiumMovement::amount)
                .reduce(
                        Money.zero(currency),
                        Money::add);
    }

    private void validateCurrency(
            PremiumMovement movement,
            List<PremiumMovement> history) {

        boolean inconsistentCurrency = history.stream()
                .anyMatch(existing -> !existing.amount().currency()
                        .equals(movement.amount().currency()));

        if (inconsistentCurrency) {
            throw new BusinessException(
                    ErrorCode.INVALID_PREMIUM_MOVEMENT,
                    "Movement currency must match policy currency");
        }
    }

    private void validateDuplicateMovement(
            PremiumMovement movement,
            List<PremiumMovement> history) {

        boolean duplicated = switch (movement.type()) {

            case ISSUE -> history.stream()
                    .anyMatch(existing -> existing.type() == MovementType.ISSUE);

            case ENDORSEMENT -> history.stream()
                    .anyMatch(existing -> existing.type() == MovementType.ENDORSEMENT
                            && Objects.equals(
                                    existing.policyVersionNumber(),
                                    movement.policyVersionNumber()));

            case CANCELLATION -> history.stream()
                    .anyMatch(existing -> existing.type() == MovementType.CANCELLATION
                            && Objects.equals(
                                    existing.cancellationId(),
                                    movement.cancellationId()));

            case ENDORSEMENT_REVERSAL, CANCELLATION_REVERSAL -> history.stream()
                    .anyMatch(existing -> existing.type() == movement.type()
                            && Objects.equals(
                                    existing.relatedMovementId(),
                                    movement.relatedMovementId()));

            case ADJUSTMENT -> false;
        };

        if (duplicated) {
            throw new BusinessException(
                    ErrorCode.PREMIUM_MOVEMENT_ALREADY_EXISTS,
                    "Financial movement already registered: "
                            + movement.type());
        }
    }

    private void validateRelatedMovement(
            PremiumMovement movement,
            List<PremiumMovement> history) {

        if (!movement.type().requiresRelatedMovement()) {
            return;
        }

        PremiumMovement related = history.stream()
                .filter(existing -> existing.id().equals(
                        movement.relatedMovementId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.PREMIUM_MOVEMENT_NOT_FOUND,
                        "Related movement not found"));

        if (!related.policyId().equals(movement.policyId())) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Related movement belongs to another policy");
        }

        if (!related.amount().currency()
                .equals(movement.amount().currency())) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Related movement currency mismatch");
        }

        if (related.aggregateVersion() >= movement.aggregateVersion()) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Related movement must belong to an earlier operation");
        }

        if (movement.createdAt().isBefore(related.createdAt())) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Movement cannot precede its related movement");
        }

        switch (movement.type()) {

            case ENDORSEMENT_REVERSAL, CANCELLATION_REVERSAL ->
                validateReversal(movement, related);

            case ADJUSTMENT ->
                validateAdjustment(movement, related);

            default -> throw new IllegalStateException(
                    "Unsupported related movement type");
        }
    }

    private void validateReversal(
            PremiumMovement reversal,
            PremiumMovement original) {

        if (reversal.type() == MovementType.ENDORSEMENT_REVERSAL) {
            if (original.type() != MovementType.ENDORSEMENT || !Objects.equals(original.policyVersionNumber(), reversal.policyVersionNumber()))
                throw new BusinessException(ErrorCode.INVALID_MOVEMENT_REFERENCE, "Endorsement reference mismatch");
        } else if (original.type() != MovementType.CANCELLATION) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Reversal must reference a cancellation movement");
        }

        if (!Objects.equals(
                reversal.cancellationId(),
                original.cancellationId())) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Cancellation reference mismatch");
        }

        if (!reversal.effectiveDate()
                .equals(original.effectiveDate())) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Reversal effective date mismatch");
        }

        if (!reversal.amount().equals(
                original.amount().negate())) {

            throw new BusinessException(
                    ErrorCode.INVALID_PREMIUM_MOVEMENT,
                    "Reversal must compensate the original amount");
        }
    }

    private void validateAdjustment(
            PremiumMovement adjustment,
            PremiumMovement original) {

        if (original.type() != MovementType.ENDORSEMENT) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Adjustment must reference an endorsement movement");
        }

        if (!Objects.equals(
                adjustment.policyVersionNumber(),
                original.policyVersionNumber())) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Adjustment policy version mismatch");
        }

        if (adjustment.cancellationId() != null) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Adjustment cannot reference a cancellation directly");
        }

        if (!adjustment.effectiveDate()
                .equals(original.effectiveDate())) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Adjustment effective date mismatch");
        }

    }

    private void validateMovement(
            PremiumMovement movement,
            List<PremiumMovement> history) {

        if (movement.type() == MovementType.ISSUE) {

            if (!history.isEmpty()) {
                throw new BusinessException(
                        ErrorCode.INVALID_PREMIUM_MOVEMENT,
                        "Issuance must be the first financial movement");
            }

            if (movement.aggregateVersion() != 1) {
                throw new BusinessException(
                        ErrorCode.INVALID_PREMIUM_MOVEMENT,
                        "Issuance aggregate version must be one");
            }

        } else {

            boolean issued = history.stream()
                    .anyMatch(existing -> existing.type() == MovementType.ISSUE);

            if (!issued) {
                throw new BusinessException(
                        ErrorCode.INVALID_PREMIUM_MOVEMENT,
                        "Policy issuance movement is required");
            }

            if (movement.aggregateVersion() <= 1) {
                throw new BusinessException(
                        ErrorCode.INVALID_PREMIUM_MOVEMENT,
                        "Invalid financial operation version");
            }
        }

        validateCurrency(movement, history);
        validateDuplicateMovement(movement, history);
        validateRelatedMovement(movement, history);
    }
}