package com.northgate.simple.defaults.messaging;

import java.nio.charset.StandardCharsets;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.beans.event.EventEnvelope;
import com.northgate.simple.defaults.models.entity.OutboxEvent;

/**
 * Integration events ↔ their wire formats: the envelope ↔ JSON text (stored in
 * the outbox), and an outbox row ↔ RabbitMQ message (bytes + properties).
 */
@Component
public class EventSerializer {

    public static final String APP_ID = "northgate-simple";

    private final JsonSerializer json;

    public EventSerializer(JsonSerializer json) {
        this.json = json;
    }

    /** Envelope → JSON text. */
    public String marshal(EventEnvelope envelope) {
        return json.marshal(envelope);
    }

    /** JSON text → envelope. */
    public EventEnvelope unmarshal(String body) {
        return json.unmarshal(body, EventEnvelope.class);
    }

    /** Outbox row → RabbitMQ message. */
    public Message marshalMessage(OutboxEvent event) {
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding("UTF-8");
        properties.setMessageId(event.eventId().toString());
        properties.setAppId(APP_ID);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        return new Message(event.body().getBytes(StandardCharsets.UTF_8), properties);
    }

    /** RabbitMQ message → envelope. */
    public EventEnvelope unmarshalMessage(Message message) {
        return unmarshal(new String(message.getBody(), StandardCharsets.UTF_8));
    }
}
