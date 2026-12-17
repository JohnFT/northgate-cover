package com.northgate.insurance.ledger.internal.adapter.out.persistence.mappers;

import java.util.Currency;
import java.util.Objects;

import com.northgate.insurance.ledger.internal.adapter.out.persistence.entities.PremiumMovementEntity;
import com.northgate.insurance.ledger.internal.domain.entities.PremiumMovement;
import com.northgate.insurance.ledger.internal.domain.valueobjects.MovementId;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.user.api.models.UserId;

public class PremiumMovementMapper {

    public PremiumMovement toDomain(
            PremiumMovementEntity entity) {

        Objects.requireNonNull(entity);

        MovementId relatedMovementId = entity.getRelatedMovementId() == null
                ? null
                : new MovementId(
                        entity.getRelatedMovementId());

        return new PremiumMovement(
                new MovementId(entity.getId()),
                entity.getPolicyId(),
                entity.getType(),
                new Money(
                        entity.getAmount(),
                        Currency.getInstance(entity.getCurrency())),
                entity.getEffectiveDate(),
                entity.getCreatedAt(),
                new UserId(entity.getPerformedBy()),
                entity.getReason(),
                entity.getPolicyVersionNumber(),
                entity.getCancellationId(),
                relatedMovementId,
                entity.getAggregateVersion());
    }

    public PremiumMovementEntity toEntity(
            PremiumMovement movement) {

        Objects.requireNonNull(movement);

        return new PremiumMovementEntity(
                movement.id().value(),
                movement.policyId(),
                movement.type(),
                movement.amount().amount(),
                movement.amount().currency().getCurrencyCode(),
                movement.effectiveDate(),
                movement.createdAt(),
                movement.performedBy().value(),
                movement.reason(),
                movement.policyVersionNumber(),
                movement.cancellationId(),
                movement.relatedMovementId() == null
                        ? null
                        : movement.relatedMovementId().value(),
                movement.aggregateVersion());
    }
}