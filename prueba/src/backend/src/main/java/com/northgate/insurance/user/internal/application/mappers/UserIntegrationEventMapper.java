package com.northgate.insurance.user.internal.application.mappers;

import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;
import com.northgate.insurance.user.internal.domain.events.UserActivated;
import com.northgate.insurance.user.internal.domain.events.UserCreated;
import com.northgate.insurance.user.internal.domain.events.UserDeactivated;

/**
 * User events are audit-only (ADR 0004, "Event routing").
 *
 * <p>
 * Schema 1 published {@code user.user.created}, {@code user.user.activated}
 * and {@code user.user.deactivated}, but no queue is bound to {@code user.#}
 * and no module consumes them: with mandatory publishing every one of them
 * would be returned as unroutable. They remain recorded in the immutable
 * audit log, in the same transaction as the state change. Publishing resumes
 * only together with a real consumer and its queue binding.
 *
 * <p>
 * Every user event is still matched explicitly, so a new user event must be
 * classified here instead of being silently dropped.
 */
public class UserIntegrationEventMapper
        implements IntegrationEventMapperInterface {

    @Override
    public Optional<IntegrationEvent> map(
            DomainEventInterface event,
            EventContext context) {

        Objects.requireNonNull(event, "Event is required");
        Objects.requireNonNull(context, "Event context is required");

        return switch (event) {

            case UserCreated e -> Optional.empty();

            case UserDeactivated e -> Optional.empty();

            case UserActivated e -> Optional.empty();

            default -> throw new IllegalArgumentException(
                    "Unsupported user event: " + event.eventType());
        };
    }
}
