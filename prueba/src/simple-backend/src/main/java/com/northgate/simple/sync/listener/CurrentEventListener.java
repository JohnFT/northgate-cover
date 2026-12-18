package com.northgate.simple.sync.listener;

import com.northgate.simple.sync.interfaces.ImportCurrentEventTaskInterface;
import com.northgate.simple.sync.serializer.EventSerializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Entry point for the main backend's events, like a controller for HTTP. */
@Component
@ConditionalOnProperty(prefix = "simple.sync", name = "enabled", havingValue = "true")
public class CurrentEventListener {

    /** Started by {@link SyncStartup} once the initial copy is done. */
    public static final String LISTENER_ID = "current-events";

    private static final Logger LOGGER = LoggerFactory.getLogger(CurrentEventListener.class);

    private final EventSerializer events;
    private final ImportCurrentEventTaskInterface importEvent;

    public CurrentEventListener(EventSerializer events, ImportCurrentEventTaskInterface importEvent) {
        this.events = events;
        this.importEvent = importEvent;
    }

    @RabbitListener(id = LISTENER_ID, queues = "${simple.sync.queue}", autoStartup = "false")
    public void onMessage(Message message) {
        var event = events.unmarshalMessage(message);
        // Same MDC keys as the main backend, so one correlationId finds the whole flow in the logs.
        try (var eventScope = MDC.putCloseable("eventId", String.valueOf(event.eventId()));
                var correlationScope = MDC.putCloseable("correlationId", String.valueOf(event.correlationId()))) {
            importEvent.execute(event);
            LOGGER.info("Imported {} {} v{} seq {}", event.eventType(), event.aggregateId(),
                    event.aggregateVersion(), event.eventSequence());
        }
    }
}
