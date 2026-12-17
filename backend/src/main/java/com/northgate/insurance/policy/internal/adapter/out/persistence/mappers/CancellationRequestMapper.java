package com.northgate.insurance.policy.internal.adapter.out.persistence.mappers;

import java.util.Objects;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.CancellationRequestEntity;
import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.valuobjects.CancellationId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.user.api.models.UserId;

public class CancellationRequestMapper {
    public CancellationRequest toDomain(
            CancellationRequestEntity entity) {

        Objects.requireNonNull(entity);

        UserId withdrawnBy = entity.getWithdrawnBy() != null
                ? new UserId(entity.getWithdrawnBy())
                : null;

        return CancellationRequest.rehydrate(
                new CancellationId(entity.getId()),
                entity.getEffectiveDate(),
                entity.getRequestedAt(),
                new UserId(entity.getRequestedBy()),
                entity.getReason(),
                entity.getWithdrawnAt(),
                withdrawnBy,
                entity.getWithdrawalReason());
    }

    public CancellationRequestEntity toEntity(
            PolicyId policyId,
            CancellationRequest cancellation) {

        Objects.requireNonNull(policyId);
        Objects.requireNonNull(cancellation);

        CancellationRequestEntity entity = new CancellationRequestEntity(
                cancellation.getId().value(),
                policyId.value(),
                cancellation.getEffectiveDate(),
                cancellation.getRequestedAt(),
                cancellation.getRequestedBy().value(),
                cancellation.getReason());

        if (cancellation.isWithdrawn()) {

            entity.registerWithdrawal(
                    cancellation.getWithdrawnAt(),
                    cancellation.getWithdrawnBy().value(),
                    cancellation.getWithdrawalReason());
        }

        return entity;
    }

    public void updateEntity(
            CancellationRequest cancellation,
            CancellationRequestEntity entity) {

        Objects.requireNonNull(cancellation);
        Objects.requireNonNull(entity);

        if (!cancellation.getId().value()
                .equals(entity.getId())) {

            throw new IllegalArgumentException(
                    "Cancellation identifiers do not match");
        }

        if (entity.isWithdrawn()) {

            validateExistingWithdrawal(cancellation, entity);

            return;
        }

        if (cancellation.isWithdrawn()) {

            entity.registerWithdrawal(
                    cancellation.getWithdrawnAt(),
                    cancellation.getWithdrawnBy().value(),
                    cancellation.getWithdrawalReason());
        }
    }

    private void validateExistingWithdrawal(
            CancellationRequest cancellation,
            CancellationRequestEntity entity) {

        if (!cancellation.isWithdrawn()) {

            throw new IllegalStateException(
                    "Cannot revert a cancellation withdrawal");
        }

        boolean sameWithdrawal = Objects.equals(
                cancellation.getWithdrawnAt(),
                entity.getWithdrawnAt())
                && Objects.equals(
                        cancellation.getWithdrawnBy().value(),
                        entity.getWithdrawnBy())
                && Objects.equals(
                        cancellation.getWithdrawalReason(),
                        entity.getWithdrawalReason());

        if (!sameWithdrawal) {

            throw new IllegalStateException(
                    "Cannot modify an existing withdrawal");
        }
    }

}