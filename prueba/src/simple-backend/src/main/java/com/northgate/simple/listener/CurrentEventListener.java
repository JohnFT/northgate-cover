package com.northgate.simple.listener;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.northgate.simple.marshaller.EventMarshaller;
import com.northgate.simple.task.sync.ImportCurrentEventTask;

/** Entry point for the main backend's events, like a controller for HTTP. */
@Component
@ConditionalOnProperty(prefix = "simple.sync", name = "enabled", havingValue = "true")
public class CurrentEventListener {

    private final EventMarshaller events;
    private final ImportCurrentEventTask importEvent;

    public CurrentEventListener(EventMarshaller events, ImportCurrentEventTask importEvent) {
        this.events = events;
        this.importEvent = importEvent;
    }

    @RabbitListener(queues = "${simple.sync.queue}")
    public void onMessage(Message message) {
        importEvent.execute(events.unmarshalMessage(message));
    }
}
