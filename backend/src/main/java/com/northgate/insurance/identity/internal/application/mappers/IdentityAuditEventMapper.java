package com.northgate.insurance.identity.internal.application.mappers;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.northgate.insurance.identity.internal.domain.events.AuthenticationFailed;
import com.northgate.insurance.identity.internal.domain.events.AuthenticationStateReset;
import com.northgate.insurance.identity.internal.domain.events.CredentialsLocked;
import com.northgate.insurance.identity.internal.domain.events.CredentialsUnlocked;
import com.northgate.insurance.identity.internal.domain.events.PasswordChanged;
import com.northgate.insurance.identity.internal.domain.events.RefreshTokenRotated;
import com.northgate.insurance.identity.internal.domain.events.RoleAssigned;
import com.northgate.insurance.identity.internal.domain.events.RoleRevoked;
import com.northgate.insurance.identity.internal.domain.events.SessionCreated;
import com.northgate.insurance.identity.internal.domain.events.SessionRevoked;
import com.northgate.insurance.identity.internal.domain.events.TemporaryPasswordActivated;
import com.northgate.insurance.identity.internal.domain.events.TemporaryPasswordIssued;
import com.northgate.insurance.identity.internal.domain.events.UserCredentialsCreated;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class IdentityAuditEventMapper
                implements AuditEventMapperInterface {

        private static final String CREDENTIALS_AGGREGATE_TYPE = "UserCredentials";

        private static final String SESSION_AGGREGATE_TYPE = "AUTHENTICATION_SESSION";

        private static final String SYSTEM_ACTOR = "SYSTEM";

        @Override
        public AuditEvent map(DomainEventInterface event) {
                Objects.requireNonNull(event, "Event is required");

                return switch (event) {

                        // Credentials provisioned by the system (administrator
                        // bootstrap) have no performer and are attributed to SYSTEM.
                        case UserCredentialsCreated e -> credentialsAuditEvent(
                                        e,
                                        e.performedBy() == null
                                                        ? SYSTEM_ACTOR
                                                        : userActor(e.performedBy()),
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

                        // Requested anonymously (forgotten password): no performer.
                        case TemporaryPasswordIssued e -> createAuditEvent(
                                        e,
                                        null,
                                        "Temporary password issued for a forgotten password",
                                        Map.of(
                                                        "expiresAt",
                                                        e.expiresAt().toString()));

                        case TemporaryPasswordActivated e -> createAuditEvent(
                                        e,
                                        new UserId(e.aggregateId()),
                                        "Signed in with a temporary password",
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

                        // Session events. Metadata never contains tokens, token
                        // hashes or credentials: only identifiers, expirations and
                        // the controlled revocation reason.

                        case SessionCreated e -> sessionAuditEvent(
                                        e,
                                        userActor(e.userId()),
                                        "User authenticated",
                                        Map.of(
                                                        "userId",
                                                        e.userId().value().toString(),
                                                        "refreshTokenExpiresAt",
                                                        e.refreshTokenExpiresAt().toString(),
                                                        "sessionExpiresAt",
                                                        e.sessionExpiresAt().toString()));

                        case RefreshTokenRotated e -> sessionAuditEvent(
                                        e,
                                        userActor(e.userId()),
                                        "Refresh token rotated",
                                        Map.of(
                                                        "userId",
                                                        e.userId().value().toString(),
                                                        "previousRefreshTokenExpiresAt",
                                                        e.previousRefreshTokenExpiresAt().toString(),
                                                        "refreshTokenExpiresAt",
                                                        e.refreshTokenExpiresAt().toString(),
                                                        "sessionExpiresAt",
                                                        e.sessionExpiresAt().toString()));

                        case SessionRevoked e -> sessionAuditEvent(
                                        e,
                                        e.performedBy() == null
                                                        ? SYSTEM_ACTOR
                                                        : userActor(e.performedBy()),
                                        e.reason().name(),
                                        Map.of(
                                                        "userId",
                                                        e.userId().value().toString(),
                                                        "revocationReason",
                                                        e.reason().name()));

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
                                CREDENTIALS_AGGREGATE_TYPE,
                                event.aggregateId(),
                                event.aggregateVersion(),
                                event.eventType(),
                                performedBy == null
                                                ? null
                                                : userActor(performedBy),
                                reason,
                                event.occurredAt(),
                                metadata);
        }

        private AuditEvent credentialsAuditEvent(
                        DomainEventInterface event,
                        String performedBy,
                        String reason,
                        Map<String, String> metadata) {
                return new AuditEvent(
                                event.eventId(),
                                CREDENTIALS_AGGREGATE_TYPE,
                                event.aggregateId(),
                                event.aggregateVersion(),
                                event.eventType(),
                                performedBy,
                                reason,
                                event.occurredAt(),
                                metadata);
        }

        private AuditEvent sessionAuditEvent(
                        DomainEventInterface event,
                        String performedBy,
                        String reason,
                        Map<String, String> metadata) {
                return new AuditEvent(
                                event.eventId(),
                                SESSION_AGGREGATE_TYPE,
                                event.aggregateId(),
                                event.aggregateVersion(),
                                event.eventType(),
                                performedBy,
                                reason,
                                event.occurredAt(),
                                metadata);
        }

        private static String userActor(UserId userId) {
                return "USER:" + userId.value();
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