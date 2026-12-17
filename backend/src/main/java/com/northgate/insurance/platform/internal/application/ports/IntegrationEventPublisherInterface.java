package com.northgate.insurance.platform.internal.application.ports;

import com.northgate.insurance.platform.internal.application.models.messaging.PublicationResult;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Outbound port to the message broker. Implementations block until the
 * broker confirms, rejects or returns the message, or until a bounded
 * timeout, and report every failure as a {@link PublicationResult} instead of
 * throwing. They must never be called inside a database transaction.
 */
public interface IntegrationEventPublisherInterface {

    PublicationResult publish(IntegrationEvent event);
}
