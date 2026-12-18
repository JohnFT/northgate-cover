/**
 * Security-sensitive user lifecycle operations.
 *
 * <p>
 * Restricted named interface: only the Identity module may depend on it (it
 * is the only module that lists {@code user::security} in its allowed
 * dependencies, and an ArchUnit rule enforces it):
 * <ul>
 * <li>Changing a user's status must be coordinated with the per-user security
 * lock, administrator protection and session revocation.</li>
 * <li>System provisioning creates a user without a human actor or
 * authorization check; it is reserved for the administrator bootstrap.</li>
 * </ul>
 */
@NamedInterface("security")
package com.northgate.insurance.user.security;

import org.springframework.modulith.NamedInterface;
