package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.required;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** {@code policy.premium.movements.registered}, schema version 1. */
public record PremiumMovementsRegisteredPayload(
        UUID policyId,
        Integer movementCount,
        List<PremiumMovementPayload> movements) {

    public PremiumMovementsRegisteredPayload {
        required(policyId, "policyId");
        required(movementCount, "movementCount");
        required(movements, "movements");

        movements = List.copyOf(movements);

        if (movements.isEmpty()) {
            throw new IllegalArgumentException("At least one premium movement is required");
        }

        if (movementCount != movements.size()) {
            throw new IllegalArgumentException("Movement count does not match the movements");
        }

        var ids = new HashSet<UUID>();

        for (PremiumMovementPayload movement : movements) {
            if (!ids.add(movement.movementId())) {
                throw new IllegalArgumentException("Duplicate premium movement");
            }
        }
    }
}
