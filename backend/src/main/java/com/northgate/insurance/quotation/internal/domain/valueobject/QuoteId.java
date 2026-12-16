package com.northgate.insurance.quotation.internal.domain.valueobject;

import java.util.UUID;

public record QuoteId(UUID value) {
    public QuoteId {
        if (value == null) {
            throw new IllegalArgumentException("Quote ID is required");
        }
    }

    public static QuoteId generate() {
        return new QuoteId(UUID.randomUUID());
    }

    public static QuoteId of(String value) {
        return new QuoteId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
