package com.northgate.simple.identity.base.dto.response;

import java.time.Instant;

/** Who the BFF must email the temporary password to. */
public record TemporaryPasswordRecipientResponse(String email, String firstName, String lastName, Instant expiresAt) {
}
