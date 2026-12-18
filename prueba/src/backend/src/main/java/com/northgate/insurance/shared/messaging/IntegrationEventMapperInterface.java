package com.northgate.insurance.shared.messaging;

import java.util.Optional;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public interface IntegrationEventMapperInterface {
    Optional<IntegrationEvent> map(
            DomainEventInterface event,
            EventContext context);
}
