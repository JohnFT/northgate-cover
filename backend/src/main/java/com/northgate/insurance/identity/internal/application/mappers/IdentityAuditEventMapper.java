package com.northgate.insurance.identity.internal.application.mappers;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.northgate.insurance.identity.internal.domain.events.AuthenticationFailed;
import com.northgate.insurance.identity.internal.domain.events.AuthenticationStateReset;
import com.northgate.insurance.identity.internal.domain.events.CredentialsLocked;
import com.northgate.insurance.identity.internal.domain.events.CredentialsUnlocked;
import com.northgate.insurance.identity.internal.domain.events.PasswordChanged;
import com.northgate.insurance.identity.internal.domain.events.RoleAssigned;
import com.northgate.insurance.identity.internal.domain.events.RoleRevoked;
import com.northgate.insurance.identity.internal.domain.events.UserCredentialsCreated;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class IdentityAuditEventMapper
                implements AuditEventMapperInterface {

        private static final String AGGREGATE_TYPE = "AgentCredentials";

        @Override
        public AuditEvent map(DomainEventInterface event) {
                Objects.requireNonNull(event, "Event is required");

                return switch (event) {

                        case UserCredentialsCreated e -> createAuditEvent(
                                        e,
                                        e.performedBy(),
                                        e.reason(),
                                        Map.of(
                                                        "roles",
                                                        e.roles().stream()
                                                                        .map(role -> role.name())
                                                                        .sorted()
                                                                        .collect(Collectors.joining(","))));

                        case RoleAssigned e -> createAuditEvent(
                                        e,
                                        e.performedBy(),
                                        e.reason(),
                                        Map.of("role", e.role().name()));

                        case RoleRevoked e -> createAuditEvent(
                                        e,
                                        e.performedBy(),
                                        e.reason(),
                                        Map.of("role", e.role().name()));

                        case PasswordChanged e -> createAuditEvent(
                                        e,
                                        e.performedBy(),
                                        e.reason(),
                                        Map.of());

                        case AuthenticationFailed e -> createAuditEvent(
                                        e,
                                        null,
                                        "Authentication failed",
                                        Map.of(
                                                        "failedAttempts",
                                                        String.valueOf(e.failedAttempts())));

                        case CredentialsLocked e -> createAuditEvent(
                                        e,
                                        null,
                                        "Maximum failed attempts reached",
                                        Map.of(
                                                        "failedAttempts",
                                                        String.valueOf(e.failedAttempts()),
                                                        "lockedUntil",
                                                        e.lockedUntil().toString()));

                        case AuthenticationStateReset e -> createAuditEvent(
                                        e,
                                        new UserId(e.aggregateId()),
                                        "Successful authentication",
                                        previousState(
                                                        e.previousFailedAttempts(),
                                                        e.previousLockedUntil()));

                        case CredentialsUnlocked e -> createAuditEvent(
                                        e,
                                        e.performedBy(),
                                        e.reason(),
                                        previousState(
                                                        e.previousFailedAttempts(),
                                                        e.previousLockedUntil()));

                        default -> throw new IllegalArgumentException(
                                        "Unsupported identity event: "
                                                        + event.eventType());
                };
        }

        private AuditEvent createAuditEvent(
                        DomainEventInterface event,
                        UserId performedBy,
                        String reason,
                        Map<String, String> metadata) {
                return new AuditEvent(
                                event.eventId(),
                                AGGREGATE_TYPE,
                                event.aggregateId(),
                                event.aggregateVersion(),
                                event.eventType(),
                                performedBy == null
                                                ? null
                                                : "AGENT:" + performedBy.value(),
                                reason,
                                event.occurredAt(),
                                metadata);
        }

        private Map<String, String> previousState(
                        int failedAttempts,
                        java.time.Instant lockedUntil) {
                if (lockedUntil == null) {
                        return Map.of(
                                        "previousFailedAttempts",
                                        String.valueOf(failedAttempts));
                }

                return Map.of(
                                "previousFailedAttempts",
                                String.valueOf(failedAttempts),
                                "previousLockedUntil",
                                lockedUntil.toString());
        }
}