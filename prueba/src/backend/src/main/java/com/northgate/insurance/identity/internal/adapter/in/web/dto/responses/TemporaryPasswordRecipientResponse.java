package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.time.Instant;

public record TemporaryPasswordRecipientResponse(

        String email,

        String firstName,

        String lastName,

        Instant expiresAt

) {

    @Override
    public String toString() {

        return "TemporaryPasswordRecipientResponse[PROTECTED]";
    }
}
