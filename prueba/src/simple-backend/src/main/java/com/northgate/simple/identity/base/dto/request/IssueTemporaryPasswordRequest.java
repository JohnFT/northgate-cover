package com.northgate.simple.identity.base.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sent by the BFF, which generated the password and emails it. */
public record IssueTemporaryPasswordRequest(@NotBlank @Size(max = 255) String login,
        @NotBlank String temporaryPassword) {
}
