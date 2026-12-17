package com.northgate.insurance.platform.internal.application.exceptions;

import java.util.UUID;

public class MessagingSerializationException extends RuntimeException {

    private final UUID eventId;

    public MessagingSerializationException(
            UUID eventId,
            String message,
            Throwable cause) {
        super(message, cause);
        this.eventId = eventId;
    }

    public UUID getEventId() {
        return eventId;
    }
}