package com.northgate.insurance.identity.internal.application.commands.issuetemporarypassword;

import java.time.Instant;
import java.util.Objects;

/** Where and to whom the BFF sends the temporary password it generated. */
public record TemporaryPasswordRecipient(
        String email,
        String firstName,
        String lastName,
        Instant expiresAt) {

    public TemporaryPasswordRecipient {
        Objects.requireNonNull(email, "Email is required");
        Objects.requireNonNull(firstName, "First name is required");
        Objects.requireNonNull(lastName, "Last name is required");
        Objects.requireNonNull(expiresAt, "Expiration is required");
    }
}
