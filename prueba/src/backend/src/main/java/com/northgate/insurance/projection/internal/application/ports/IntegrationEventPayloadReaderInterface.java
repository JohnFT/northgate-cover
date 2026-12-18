package com.northgate.insurance.projection.internal.application.ports;

import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Decodes the JSON payload of an integration event into one of the payload
 * contract records in {@code models.payloads}. It reads only
 * {@link IntegrationEvent#payload()}: decoding the envelope from transport
 * bytes belongs to the messaging adapter (Phase 6.21).
 */
public interface IntegrationEventPayloadReaderInterface {

    /**
     * @throws com.northgate.insurance.projection.internal.application.exceptions.ProjectionPayloadException
     *                               if the payload does not satisfy the contract
     */
    <T> T read(IntegrationEvent event, Class<T> payloadType);
}
