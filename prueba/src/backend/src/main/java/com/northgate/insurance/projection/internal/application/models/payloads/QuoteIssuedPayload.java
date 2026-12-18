package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.required;

import java.util.UUID;

/** {@code quote.quote.issued}, schema version 1. */
public record QuoteIssuedPayload(UUID policyId, String status) {

    public QuoteIssuedPayload {
        required(policyId, "policyId");

        if (!"ISSUED".equals(status)) {
            throw new IllegalArgumentException("An issued quote must be ISSUED");
        }
    }
}
