package com.northgate.simple.defaults.models.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An integration event waiting to be published (body = the marshalled envelope). */
@Entity
@Table(name = "outbox")
public class OutboxEvent {

    @Id
    private UUID eventId;
    private String routingKey;
    private String body;
    private Instant createdAt;
    private Instant publishedAt;

    protected OutboxEvent() {
    }

    public OutboxEvent(UUID eventId, String routingKey, String body, Instant createdAt) {
        this.eventId = eventId;
        this.routingKey = routingKey;
        this.body = body;
        this.createdAt = createdAt;
    }

    public void markPublished(Instant at) {
        this.publishedAt = at;
    }

    public UUID eventId() { return eventId; }
    public String routingKey() { return routingKey; }
    public String body() { return body; }
    public Instant createdAt() { return createdAt; }
    public Instant publishedAt() { return publishedAt; }
}
