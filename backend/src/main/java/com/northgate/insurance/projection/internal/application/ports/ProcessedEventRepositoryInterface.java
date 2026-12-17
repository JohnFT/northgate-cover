package com.northgate.insurance.projection.internal.application.ports;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.InboxDisposition;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Transport independent inbox ({@code processed_events}).
 */
public interface ProcessedEventRepositoryInterface {

    /**
     * Records the event for the consumer inside the caller's transaction.
     *
     * <p>
     * Uses {@code INSERT ... ON CONFLICT DO NOTHING} on the
     * (consumer, event id) primary key: a concurrent insert of the same key
     * waits until the other transaction ends, then either reports the
     * duplicate (committed) or inserts (rolled back). Never check-then-insert.
     *
     * @return true if recorded now; false if already recorded (duplicate)
     * @throws IllegalStateException without an active transaction
     */
    boolean register(
            ProjectionConsumer consumer,
            IntegrationEvent event,
            InboxDisposition disposition,
            Instant processedAt);

    boolean contains(ProjectionConsumer consumer, UUID eventId);
}
