package com.northgate.insurance.platform.api.interfaces;

import java.util.List;

import com.northgate.insurance.platform.api.models.outbox.EventHistoryPosition;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Read access to the integration events recorded in the outbox, in a stable
 * order (occurredAt, eventId), for projection rebuilds (ADR 0004).
 *
 * <p>
 * Completeness assumption: outbox rows are never deleted (enforced by a
 * trigger since V23), so the history holds every integration event produced
 * since V6, whatever its publication status. If a retention policy ever
 * archives outbox rows, rebuilds must start from the archive.
 */
public interface IntegrationEventHistoryInterface {

    /**
     * @param after exclusive position; null starts from the oldest event
     */
    List<IntegrationEvent> readAfter(EventHistoryPosition after, int limit);
}
