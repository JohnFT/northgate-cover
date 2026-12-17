package com.northgate.insurance.user.internal.application.mappers;

import java.util.Map;
import java.util.Objects;

import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.internal.domain.events.UserActivated;
import com.northgate.insurance.user.internal.domain.events.UserCreated;
import com.northgate.insurance.user.internal.domain.events.UserDeactivated;

/**
 * Audit mapping for user creation and status changes. Metadata carries the status
 * transition only, never personal information.
 */
public class UserAuditEventMapper
        implements AuditEventMapperInterface {

    private static final String AGGREGATE_TYPE = "USER";

    private static final String SYSTEM_ACTOR = "SYSTEM";

    @Override
    public AuditEvent map(DomainEventInterface event) {

        Objects.requireNonNull(event, "Event is required");

        return switch (event) {

            case UserCreated e -> create(
                    e,
                    e.preformerdBy() == null
                            ? SYSTEM_ACTOR
                            : "USER:" + e.preformerdBy().value(),
                    e.reason(),
                    Map.of("status", e.status().name()));

            case UserDeactivated e -> create(
                    e,
                    "USER:" + e.performedBy().value(),
                    e.reason(),
                    Map.of(
                            "previousStatus", e.previousStatus().name(),
                            "status", e.status().name()));

            case UserActivated e -> create(
                    e,
                    "USER:" + e.performedBy().value(),
                    e.reason(),
                    Map.of(
                            "previousStatus", e.previousStatus().name(),
                            "status", e.status().name()));

            default -> throw new IllegalArgumentException(
                    "Unsupported user event: " + event.eventType());
        };
    }

    private AuditEvent create(
            DomainEventInterface event,
            String performedBy,
            String reason,
            Map<String, String> metadata) {

        return new AuditEvent(
                event.eventId(),
                AGGREGATE_TYPE,
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventType(),
                performedBy,
                reason,
                event.occurredAt(),
                metadata);
    }
}
