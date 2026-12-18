package com.northgate.insurance.policy.internal.application.events;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record PolicyPremiumMovementsRegistered(

        UUID eventId,

        UUID aggregateId,

        long aggregateVersion,

        Instant occurredAt,

        UserId performedBy,

        String reason,

        List<MovementInformation> movements

) implements DomainEventInterface {

    public PolicyPremiumMovementsRegistered {

        Objects.requireNonNull(eventId, "Event ID is required");

        Objects.requireNonNull(
                aggregateId,
                "Policy ID is required");

        Objects.requireNonNull(
                occurredAt,
                "Occurrence time is required");

        Objects.requireNonNull(
                performedBy,
                "Performed by is required");

        Objects.requireNonNull(
                reason,
                "Reason is required");

        Objects.requireNonNull(
                movements,
                "Premium movements are required");

        if (aggregateVersion < 1) {

            throw new IllegalArgumentException(
                    "Aggregate version must be positive");
        }

        if (reason.isBlank()) {

            throw new IllegalArgumentException(
                    "Reason cannot be blank");
        }

        reason = reason.strip();

        movements = List.copyOf(movements);

        validateMovements(
                aggregateId,
                aggregateVersion,
                movements);
    }

    public static PolicyPremiumMovementsRegistered create(
            UUID policyId,
            long aggregateVersion,
            Instant occurredAt,
            UserId performedBy,
            String reason,
            List<MovementInformation> movements) {

        return new PolicyPremiumMovementsRegistered(
                UUID.randomUUID(),
                policyId,
                aggregateVersion,
                occurredAt,
                performedBy,
                reason,
                movements);
    }

    private static void validateMovements(
            UUID policyId,
            long aggregateVersion,
            List<MovementInformation> movements) {

        if (movements.isEmpty()) {

            throw new IllegalArgumentException(
                    "At least one premium movement is required");
        }

        Set<UUID> movementIds = new HashSet<>();

        var currency = movements.getFirst()
                .amount().currency();

        for (MovementInformation movement : movements) {

            if (!policyId.equals(movement.policyId())) {

                throw new IllegalArgumentException(
                        "Movement belongs to another policy");
            }

            if (movement.aggregateVersion() != aggregateVersion) {

                throw new IllegalArgumentException(
                        "Movement aggregate version does not match");
            }

            if (!currency.equals(
                    movement.amount().currency())) {

                throw new IllegalArgumentException(
                        "Movement currencies must match");
            }

            if (!movementIds.add(movement.movementId())) {

                throw new IllegalArgumentException(
                        "Duplicate premium movement");
            }
        }
    }

    @Override
    public String eventType() {

        return "PolicyPremiumMovementsRegistered";
    }
}