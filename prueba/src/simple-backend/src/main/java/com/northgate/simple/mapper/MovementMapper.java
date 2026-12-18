package com.northgate.simple.mapper;

import static com.northgate.simple.mapper.Rows.date;
import static com.northgate.simple.mapper.Rows.instant;
import static com.northgate.simple.mapper.Rows.integer;
import static com.northgate.simple.mapper.Rows.uuid;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.simple.bean.entity.Movement;
import com.northgate.simple.bean.response.MoneyResponse;
import com.northgate.simple.bean.response.MovementResponse;

/** premium_movements row ↔ Movement ↔ MovementResponse. */
public final class MovementMapper {

    public static final RowMapper<Movement> ROW = (rs, n) -> new Movement(
            uuid(rs, "id"), uuid(rs, "policy_id"), rs.getString("type"), rs.getBigDecimal("amount"),
            rs.getString("currency"), date(rs, "effective_date"), integer(rs, "policy_version_number"),
            uuid(rs, "cancellation_id"), uuid(rs, "related_movement_id"), rs.getString("reason"),
            instant(rs, "created_at"), uuid(rs, "created_by"));

    private MovementMapper() {
    }

    public static MovementResponse toResponse(Movement m) {
        return new MovementResponse(m.id(), m.type(), new MoneyResponse(m.amount(), m.currency()),
                m.effectiveDate(), m.policyVersionNumber(), m.cancellationId(), m.relatedMovementId(), m.reason(),
                m.createdAt());
    }
}
