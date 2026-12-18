package com.northgate.insurance.identity.internal.application.commands.createuser;

import java.time.Instant;
import java.util.Set;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.user.api.models.UserId;

/**
 * @param initialPasswordExpiresAt until when the identification number signs in
 */
public record CreatedUser(
        UserId userId,
        String username,
        String email,
        Set<Role> roles,
        Instant initialPasswordExpiresAt) {
}
