package com.northgate.simple.defaults.tasks.sync;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.models.entity.Movement;
import com.northgate.simple.defaults.beans.event.EventEnvelope;
import com.northgate.simple.defaults.models.entity.OutboxEvent;
import com.northgate.simple.defaults.config.SimpleProperties;
import com.northgate.simple.defaults.mappers.EventMapper;
import com.northgate.simple.defaults.messaging.EventSerializer;
import com.northgate.simple.defaults.messaging.JsonSerializer;
import com.northgate.simple.defaults.repositories.OutboxRepository;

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
        UUID correlation = UUID.randomUUID();
        write(new EventEnvelope(UUID.randomUUID(), eventType, EventEnvelope.SCHEMA_VERSION, "QUOTE", quoteId,
                version, 1, 1, clock.instant(), correlation, correlation, routingKey, json.marshalTree(payload)));
    }

    public void policy(String eventType, String routingKey, UUID policyId, long version, Map<String, Object> payload,
            Movement movement) {
        UUID correlation = UUID.randomUUID();
        var now = clock.instant();
        write(new EventEnvelope(UUID.randomUUID(), eventType, EventEnvelope.SCHEMA_VERSION, "POLICY", policyId,
                version, 1, 2, now, correlation, correlation, routingKey, json.marshalTree(payload)));
        write(new EventEnvelope(UUID.randomUUID(), "PolicyPremiumMovementsRegistered", EventEnvelope.SCHEMA_VERSION,
                "POLICY", policyId, version, 2, 2, now, correlation, correlation,
                "policy.premium.movements.registered", json.marshalTree(EventMapper.movementsRegistered(movement, version))));
    }

    private void write(EventEnvelope envelope) {
        outbox.save(new OutboxEvent(envelope.eventId(), prefix + envelope.routingKey(), events.marshal(envelope),
                envelope.occurredAt()));
    }
}
