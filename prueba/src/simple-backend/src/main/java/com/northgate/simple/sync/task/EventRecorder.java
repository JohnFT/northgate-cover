package com.northgate.simple.sync.task;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.sync.entity.OutboxEvent;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.model.EventEnvelope;
import com.northgate.simple.sync.repository.OutboxRepository;
import com.northgate.simple.sync.serializer.EventSerializer;
import com.northgate.simple.sync.serializer.JsonSerializer;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.slf4j.MDC;

import org.springframework.stereotype.Component;

/**
 * Writes the integration events of a change into the outbox, inside the task's
 * transaction. Quotes emit one event per version; policy commands two (the
 * lifecycle event and its premium movement), like the main backend.
 */
@Component
public class EventRecorder {

    private final OutboxRepository outbox;
    private final EventSerializer events;
    private final JsonSerializer json;
    private final String prefix;
    private final Clock clock;

    public EventRecorder(OutboxRepository outbox, EventSerializer events, JsonSerializer json,
            SimpleProperties properties, Clock clock) {
        this.outbox = outbox;
        this.events = events;
        this.json = json;
        this.prefix = properties.sync().publishPrefix();
        this.clock = clock;
    }

    public void quote(String eventType, String routingKey, UUID quoteId, long version, Map<String, Object> payload) {
        UUID correlation = correlationId();
        write(new EventEnvelope(UUID.randomUUID(), eventType, EventEnvelope.SCHEMA_VERSION, "QUOTE", quoteId,
                version, 1, 1, clock.instant(), correlation, correlation, routingKey, json.marshalTree(payload)));
    }

    public void policy(String eventType, String routingKey, UUID policyId, long version, Map<String, Object> payload,
            Movement movement) {
        UUID correlation = correlationId();
        var now = clock.instant();
        write(new EventEnvelope(UUID.randomUUID(), eventType, EventEnvelope.SCHEMA_VERSION, "POLICY", policyId,
                version, 1, 2, now, correlation, correlation, routingKey, json.marshalTree(payload)));
        write(new EventEnvelope(UUID.randomUUID(), "PolicyPremiumMovementsRegistered", EventEnvelope.SCHEMA_VERSION,
                "POLICY", policyId, version, 2, 2, now, correlation, correlation,
                "policy.premium.movements.registered", json.marshalTree(EventMapper.movementsRegistered(movement, version))));
    }

    /** The request's correlation id (RequestLogFilter), so the event can be followed in the logs; else a new one. */
    private static UUID correlationId() {
        try {
            String current = MDC.get("correlationId");
            return current == null ? UUID.randomUUID() : UUID.fromString(current);
        } catch (IllegalArgumentException notAUuid) {
            return UUID.randomUUID();
        }
    }

    private void write(EventEnvelope envelope) {
        outbox.save(new OutboxEvent(envelope.eventId(), prefix + envelope.routingKey(), events.marshal(envelope),
                envelope.occurredAt()));
    }
}
