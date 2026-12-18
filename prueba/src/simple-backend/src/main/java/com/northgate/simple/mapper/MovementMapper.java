package com.northgate.simple.mapper;

import com.northgate.simple.bean.entity.Movement;
import com.northgate.simple.bean.response.MoneyResponse;
import com.northgate.simple.bean.response.MovementResponse;

/** premium_movements row ↔ Movement ↔ MovementResponse. */
public final class MovementMapper {

    private MovementMapper() {
    }

    public static MovementResponse toResponse(Movement m) {
        return new MovementResponse(m.id(), m.type(), new MoneyResponse(m.amount(), m.currency()),
                m.effectiveDate(), m.policyVersionNumber(), m.cancellationId(), m.relatedMovementId(), m.reason(),
                m.createdAt());
    }
}
