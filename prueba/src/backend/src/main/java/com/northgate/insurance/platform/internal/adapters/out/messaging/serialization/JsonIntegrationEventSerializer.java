package com.northgate.insurance.platform.internal.adapters.out.messaging.serialization;

import com.northgate.insurance.platform.internal.application.exceptions.MessagingSerializationException;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventSerializerInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public class JsonIntegrationEventSerializer
        implements IntegrationEventSerializerInterface {

    private final ObjectMapper objectMapper;

    public JsonIntegrationEventSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public byte[] serialize(IntegrationEvent event) {
        if (!event.isSealed()) {
            throw new MessagingSerializationException(
                    event.eventId(),
                    "Schema-2 integration event without a version event count",
                    null);
        }

        try {
            JsonNode payload = objectMapper.readTree(event.payload());

            if (payload == null || !payload.isObject()) {
                throw new MessagingSerializationException(
                        event.eventId(),
                        "Integration event payload must be a JSON object",
                        null);
            }

            IntegrationEventEnvelope envelope = new IntegrationEventEnvelope(
                    event.eventId(),
                    event.eventType(),
                    event.schemaVersion(),
                    event.aggregateType(),
                    event.aggregateId(),
                    event.aggregateVersion(),
                    event.eventSequence(),
                    event.versionEventCount(),
                    event.occurredAt(),
                    event.correlationId(),
                    event.causationId(),
                    event.routingKey(),
                    payload);

            return objectMapper.writeValueAsBytes(envelope);

        } catch (JacksonException exception) {
            throw new MessagingSerializationException(
                    event.eventId(),
                    "Failed to serialize integration event",
                    exception);
        }
    }
}