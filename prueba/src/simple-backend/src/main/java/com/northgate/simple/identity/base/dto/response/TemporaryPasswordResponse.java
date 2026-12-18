package com.northgate.simple.identity.base.dto.response;

/** Shown once: the user must change it at the next login. */
public record TemporaryPasswordResponse(UserResponse user, String temporaryPassword) {
}
