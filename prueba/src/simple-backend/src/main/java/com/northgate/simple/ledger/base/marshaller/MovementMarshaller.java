package com.northgate.simple.ledger.base.marshaller;

import com.northgate.simple.ledger.base.dto.response.MovementResponse;
import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.shared.dto.MoneyResponse;

/** Movement entity → endpoint response. */
public final class MovementMarshaller {

    private MovementMarshaller() {
    }

    public static MovementResponse toResponse(Movement m) {
        return new MovementResponse(m.id(), m.type(), new MoneyResponse(m.amount(), m.currency()), m.effectiveDate(),
                m.policyVersionNumber(), m.cancellationId(), m.relatedMovementId(), m.reason(), m.createdAt(),
                m.createdBy(), m.aggregateVersion());
    }
}
