package com.northgate.simple.defaults.models.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An event of the main backend already applied here. */
@Entity
@Table(name = "processed_events")
public class ProcessedEvent {

    @Id
    private UUID eventId;
    private String routingKey;
    private Instant processedAt;

    protected ProcessedEvent() {
    }

    public ProcessedEvent(UUID eventId, String routingKey, Instant processedAt) {
        this.eventId = eventId;
        this.routingKey = routingKey;
        this.processedAt = processedAt;
    }
}
