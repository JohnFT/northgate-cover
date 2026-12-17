package com.northgate.insurance.projection.internal.application.ports;

import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionResult;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Inbound port for every transport. A message listener (Phase 6.21
 * integration) deserializes the envelope into an {@link IntegrationEvent},
 * calls {@link #process} outside any transaction, and acknowledges the
 * message only after it returns normally. Every returned outcome has been
 * committed. An exception means nothing was committed; the event is not
 * marked as processed and may be redelivered.
 */
public interface ProjectionEventProcessorInterface {

    ProjectionResult process(
            ProjectionConsumer consumer,
            IntegrationEvent event);
}
