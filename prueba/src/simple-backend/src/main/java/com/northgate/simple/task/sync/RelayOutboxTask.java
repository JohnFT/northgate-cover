package com.northgate.simple.task.sync;

import java.time.Clock;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.event.OutboxEvent;
import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.marshaller.EventMarshaller;
import com.northgate.simple.repository.OutboxRepository;

/**
 * Sends pending outbox rows to RabbitMQ. At least once: a row is marked only
 * after the send, and both consumers are idempotent by event id.
 */
@Component
@ConditionalOnProperty(prefix = "simple.sync", name = "enabled", havingValue = "true")
public class RelayOutboxTask {

    private final OutboxRepository outbox;
    private final RabbitTemplate rabbit;
    private final String exchange;
    private final EventMarshaller events;
    private final Clock clock;

    public RelayOutboxTask(OutboxRepository outbox, RabbitTemplate rabbit, EventMarshaller events,
            SimpleProperties properties, Clock clock) {
        this.events = events;
        this.outbox = outbox;
        this.rabbit = rabbit;
        this.exchange = properties.sync().exchange();
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${simple.sync.relay-interval}")
    @Transactional
    public int execute() {
        var pending = outbox.lockPending(50);
        for (OutboxEvent event : pending) {
            rabbit.send(exchange, event.routingKey(), events.marshalMessage(event));
            outbox.markPublished(event.eventId(), clock.instant());
        }
        return pending.size();
    }
}
