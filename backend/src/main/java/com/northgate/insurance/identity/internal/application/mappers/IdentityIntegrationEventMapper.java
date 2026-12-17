package com.northgate.insurance.identity.internal.application.mappers;

import java.util.Objects;
import java.util.Optional;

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
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;

public class IdentityIntegrationEventMapper
        implements IntegrationEventMapperInterface {

    @Override
    public Optional<IntegrationEvent> map(
            DomainEventInterface event,
            EventContext context) {
        Objects.requireNonNull(event, "Event is required");
        Objects.requireNonNull(context, "Event context is required");

        return switch (event) {
            case UserCredentialsCreated e -> Optional.empty();
            case RoleAssigned e -> Optional.empty();
            case RoleRevoked e -> Optional.empty();
            case PasswordChanged e -> Optional.empty();
            case TemporaryPasswordIssued e -> Optional.empty();
            case TemporaryPasswordActivated e -> Optional.empty();
            case AuthenticationFailed e -> Optional.empty();
            case CredentialsLocked e -> Optional.empty();
            case AuthenticationStateReset e -> Optional.empty();
            case CredentialsUnlocked e -> Optional.empty();

            // Session events are audited in the same transaction but are not
            // published to other services yet.
            case SessionCreated e -> Optional.empty();
            case RefreshTokenRotated e -> Optional.empty();
            case SessionRevoked e -> Optional.empty();

            default -> throw new IllegalArgumentException(
                    "Unsupported identity event: "
                            + event.eventType());
        };
    }
}