package com.northgate.insurance.shared.interfaces;

import java.time.Instant;
import java.util.UUID;

public interface DomainEventInterface {
    UUID eventId();

    UUID aggregateId();

    long aggregateVersion();

    Instant occurredAt();

    String eventType();
}