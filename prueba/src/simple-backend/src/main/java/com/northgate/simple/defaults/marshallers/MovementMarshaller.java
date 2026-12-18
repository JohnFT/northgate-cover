package com.northgate.simple.defaults.marshallers;

import com.northgate.simple.defaults.models.entity.Movement;
import com.northgate.simple.defaults.beans.response.MoneyResponse;
import com.northgate.simple.defaults.beans.response.MovementResponse;

/** Movement entity → endpoint response. */
public final class MovementMarshaller {

    private MovementMarshaller() {
    }

    public static MovementResponse toResponse(Movement m) {
        return new MovementResponse(m.id(), m.type(), new MoneyResponse(m.amount(), m.currency()),
                m.effectiveDate(), m.policyVersionNumber(), m.cancellationId(), m.relatedMovementId(), m.reason(),
                m.createdAt());
    }
}
