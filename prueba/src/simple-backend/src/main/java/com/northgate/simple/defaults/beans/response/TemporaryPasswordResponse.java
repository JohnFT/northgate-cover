package com.northgate.simple.defaults.beans.response;

/** Shown once: the user must change it at the next login. */
public record TemporaryPasswordResponse(UserResponse user, String temporaryPassword) {
}
