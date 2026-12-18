package com.northgate.simple.defaults.messaging;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.messaging.EventSerializer;
import com.northgate.simple.defaults.interfaces.ImportCurrentEventTaskInterface;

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
