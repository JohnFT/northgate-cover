package com.northgate.simple.identity.base.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Username or email, and password. */
public record LoginRequest(@NotBlank @Size(max = 255) String username, @NotBlank @Size(max = 128) String password) {
}
