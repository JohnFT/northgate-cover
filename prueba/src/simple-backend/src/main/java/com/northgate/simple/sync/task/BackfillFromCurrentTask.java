package com.northgate.simple.sync.task;

import com.northgate.simple.sync.entity.CurrentOutboxMessage;
import com.northgate.simple.sync.interfaces.BackfillFromCurrentTaskInterface;
import com.northgate.simple.sync.interfaces.ImportCurrentEventTaskInterface;
import com.northgate.simple.sync.model.EventEnvelope;
import com.northgate.simple.sync.repository.CurrentOutboxRepository;
import com.northgate.simple.sync.serializer.JsonSerializer;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Replays the main backend's outbox (it is never deleted, so it holds every
 * event) through {@link ImportCurrentEventTask}, one transaction per event.
 * Already applied events and echoes of this backend's own are skipped there.
 * The first failure stops the copy: later events of that aggregate would fail too.
 */
@Component
public class BackfillFromCurrentTask implements BackfillFromCurrentTaskInterface {

    private static final Logger LOG = LoggerFactory.getLogger(BackfillFromCurrentTask.class);
    private static final int PAGE_SIZE = 500;

    private final CurrentOutboxRepository currentOutbox;
    private final ImportCurrentEventTaskInterface importEvent;
    private final JsonSerializer json;

    public BackfillFromCurrentTask(CurrentOutboxRepository currentOutbox,
            ImportCurrentEventTaskInterface importEvent, JsonSerializer json) {
        this.currentOutbox = currentOutbox;
        this.importEvent = importEvent;
        this.json = json;
    }

    @Override
    public int execute() {
        long otherSchemas = currentOutbox.countOtherSchemas();
        if (otherSchemas > 0) {
            LOG.warn("Backfill: {} quote/policy events of an older schema version are not copied", otherSchemas);
        }
        Instant occurredAt = Instant.EPOCH;
        UUID aggregateId = new UUID(0, 0);
        long aggregateVersion = -1;
        int eventSequence = -1;
        int read = 0;
        int imported = 0;
        while (true) {
            var page = currentOutbox.findPageAfter(occurredAt, aggregateId, aggregateVersion, eventSequence,
                    PAGE_SIZE);
            for (CurrentOutboxMessage message : page) {
                try {
                    if (importEvent.execute(envelope(message))) {
                        imported++;
                    }
                } catch (RuntimeException e) {
                    LOG.error("Backfill stopped at event {} ({} of {} {}); {} events copied so far",
                            message.eventId(), message.routingKey(), message.aggregateType(),
                            message.aggregateId(), imported, e);
                    throw e;
                }
                read++;
            }
            if (page.size() < PAGE_SIZE) {
                break;
            }
            var last = page.getLast();
            occurredAt = last.occurredAt();
            aggregateId = last.aggregateId();
            aggregateVersion = last.aggregateVersion();
            eventSequence = last.eventSequence();
        }
        LOG.info("Backfill from the main backend: {} events read, {} copied, {} already present or ignored",
                read, imported, read - imported);
        return imported;
    }

    private EventEnvelope envelope(CurrentOutboxMessage m) {
        return new EventEnvelope(m.eventId(), m.eventType(), m.schemaVersion(), m.aggregateType(), m.aggregateId(),
                m.aggregateVersion(), m.eventSequence(), m.versionEventCount(), m.occurredAt(), m.correlationId(),
                m.causationId(), m.routingKey(), json.unmarshal(m.payload(), JsonNode.class));
    }
}
