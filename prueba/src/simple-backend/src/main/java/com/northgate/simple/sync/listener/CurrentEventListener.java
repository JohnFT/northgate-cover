package com.northgate.simple.sync.listener;

import com.northgate.simple.sync.interfaces.ImportCurrentEventTaskInterface;
import com.northgate.simple.sync.serializer.EventSerializer;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Entry point for the main backend's events, like a controller for HTTP. */
@Component
@ConditionalOnProperty(prefix = "simple.sync", name = "enabled", havingValue = "true")
public class CurrentEventListener {

    private final EventSerializer events;
    private final ImportCurrentEventTaskInterface importEvent;

    public CurrentEventListener(EventSerializer events, ImportCurrentEventTaskInterface importEvent) {
        this.events = events;
        this.importEvent = importEvent;
    }

    @RabbitListener(queues = "${simple.sync.queue}")
    public void onMessage(Message message) {
        importEvent.execute(events.unmarshalMessage(message));
    }
}
