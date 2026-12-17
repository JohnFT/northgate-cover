package com.northgate.insurance.projection.internal.adapter.out.serialization;

import java.util.Objects;

import com.northgate.insurance.projection.internal.application.exceptions.ProjectionPayloadException;
import com.northgate.insurance.projection.internal.application.ports.IntegrationEventPayloadReaderInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Decodes payload JSON into the payload contract records with a dedicated
 * mapper, so application mapper customizations cannot change how events are
 * read.
 *
 * <ul>
 * <li>Decimals are read as {@link java.math.BigDecimal} without passing
 * through {@code double}; monetary amounts written as JSON numbers or strings
 * are both accepted.</li>
 * <li>Unknown properties are ignored: producers may add fields without a new
 * schema version. Removing or retyping a field requires a new schema
 * version.</li>
 * </ul>
 */
public class JacksonIntegrationEventPayloadReader implements IntegrationEventPayloadReaderInterface {

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    @Override
    public <T> T read(IntegrationEvent event, Class<T> payloadType) {

        Objects.requireNonNull(event, "Event is required");
        Objects.requireNonNull(payloadType, "Payload type is required");

        try {
            T payload = mapper.readValue(event.payload(), payloadType);

            if (payload == null) {
                throw new ProjectionPayloadException("Empty payload in event " + event.eventId());
            }

            return payload;

        } catch (JacksonException | IllegalArgumentException exception) {
            throw new ProjectionPayloadException(
                    "Payload of event " + event.eventId() + " (" + event.routingKey()
                            + ") does not match " + payloadType.getSimpleName(),
                    exception);
        }
    }
}
