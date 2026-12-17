package com.northgate.insurance.identity.internal.domain.aggregates;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.domain.events.AuthenticationFailed;
import com.northgate.insurance.identity.internal.domain.events.AuthenticationStateReset;
import com.northgate.insurance.identity.internal.domain.events.CredentialsLocked;
import com.northgate.insurance.identity.internal.domain.events.CredentialsUnlocked;
import com.northgate.insurance.identity.internal.domain.events.PasswordChanged;
import com.northgate.insurance.identity.internal.domain.events.RoleAssigned;
import com.northgate.insurance.identity.internal.domain.events.RoleRevoked;
import com.northgate.insurance.identity.internal.domain.events.TemporaryPasswordActivated;
import com.northgate.insurance.identity.internal.domain.events.TemporaryPasswordIssued;
import com.northgate.insurance.identity.internal.domain.events.UserCredentialsCreated;
import com.northgate.insurance.identity.internal.domain.valueobjects.AuthenticationPolicy;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class UserCredentials {
        private final UserId userId;
        private final Instant createdAt;

        private PasswordHash passwordHash;
        private final Set<Role> roles;

        private int failedAttempts;
        private Instant lockedUntil;
        private Instant passwordChangedAt;

        private PasswordHash temporaryPasswordHash;
        private Instant temporaryPasswordExpiresAt;
        private boolean passwordChangeRequired;

        private long version;

        private final List<DomainEventInterface> domainEvents = new ArrayList<>();
        private final long originalVersion;

        private UserCredentials(
                        UserId userId,
                        PasswordHash passwordHash,
                        Set<Role> roles,
                        int failedAttempts,
                        Instant lockedUntil,
                        Instant passwordChangedAt,
                        PasswordHash temporaryPasswordHash,
                        Instant temporaryPasswordExpiresAt,
                        boolean passwordChangeRequired,
                        Instant createdAt,
                        long version) {
                this.userId = Objects.requireNonNull(
                                userId,
                                "User ID is required");

                this.passwordHash = Objects.requireNonNull(
                                passwordHash,
                                "Password hash is required");

                this.roles = new HashSet<>(
                                Set.copyOf(
                                                Objects.requireNonNull(roles, "Roles are required")));

                this.createdAt = Objects.requireNonNull(
                                createdAt,
                                "Creation date is required");

                this.passwordChangedAt = Objects.requireNonNull(
                                passwordChangedAt,
                                "Password change date is required");

                validateAuthenticationState(failedAttempts, lockedUntil);
                validateDates(createdAt, passwordChangedAt, lockedUntil);
                validateTemporaryPassword(
                                temporaryPasswordHash,
                                temporaryPasswordExpiresAt,
                                createdAt);
                validateVersion(version);

                this.failedAttempts = failedAttempts;
                this.lockedUntil = lockedUntil;
                this.temporaryPasswordHash = temporaryPasswordHash;
                this.temporaryPasswordExpiresAt = temporaryPasswordExpiresAt;
                this.passwordChangeRequired = passwordChangeRequired;
                this.version = version;
                this.originalVersion = version;
        }

        private static void validateAuthenticationState(
                        int failedAttempts,
                        Instant lockedUntil) {
                if (failedAttempts < 0) {
                        throw new IllegalArgumentException(
                                        "Failed attempts cannot be negative");
                }

                if (lockedUntil != null && failedAttempts == 0) {
                        throw new IllegalArgumentException(
                                        "Locked credentials must have failed attempts");
                }
        }

        private static void validateDates(
                        Instant createdAt,
                        Instant passwordChangedAt,
                        Instant lockedUntil) {
                if (passwordChangedAt.isBefore(createdAt)) {
                        throw new IllegalArgumentException(
                                        "Password change date cannot precede creation date");
                }

                if (lockedUntil != null && !lockedUntil.isAfter(createdAt)) {
                        throw new IllegalArgumentException(
                                        "Lock expiration must be after creation date");
                }
        }

        private static void validateTemporaryPassword(
                        PasswordHash temporaryPasswordHash,
                        Instant temporaryPasswordExpiresAt,
                        Instant createdAt) {
                if ((temporaryPasswordHash == null) != (temporaryPasswordExpiresAt == null)) {
                        throw new IllegalArgumentException(
                                        "A temporary password requires its expiration and vice versa");
                }

                if (temporaryPasswordExpiresAt != null
                                && !temporaryPasswordExpiresAt.isAfter(createdAt)) {
                        throw new IllegalArgumentException(
                                        "Temporary password expiration must be after creation date");
                }
        }

        private static void validateVersion(long version) {
                if (version < 1) {
                        throw new IllegalArgumentException(
                                        "Aggregate version must be greater than zero");
                }
        }

        public static UserCredentials create(
                        UserId userId,
                        PasswordHash passwordHash,
                        Set<Role> roles,
                        UserId performedBy,
                        String reason,
                        Instant now) {
                validateAuditInformation(performedBy, reason, now);

                UserCredentials credentials = new UserCredentials(
                                userId,
                                passwordHash,
                                roles,
                                0,
                                null,
                                now,
                                null,
                                null,
                                false,
                                now,
                                1L);

                credentials.registerEvent(
                                new UserCredentialsCreated(
                                                UUID.randomUUID(),
                                                credentials.userId.value(),
                                                credentials.version,
                                                now,
                                                credentials.getRoles(),
                                                performedBy,
                                                reason.strip()));

                return credentials;
        }

        /**
         * Creates credentials on behalf of the system (no human actor), such as
         * those of the initial administrator provisioned at startup. The
         * creation event carries no performer and is audited as
         * {@code SYSTEM}.
         */
        public static UserCredentials createBySystem(
                        UserId userId,
                        PasswordHash passwordHash,
                        Set<Role> roles,
                        String reason,
                        Instant now) {
                Objects.requireNonNull(
                                now,
                                "Operation date is required");

                if (reason == null || reason.isBlank()) {
                        throw new IllegalArgumentException(
                                        "Reason is required");
                }

                UserCredentials credentials = new UserCredentials(
                                userId,
                                passwordHash,
                                roles,
                                0,
                                null,
                                now,
                                null,
                                null,
                                false,
                                now,
                                1L);

                credentials.registerEvent(
                                new UserCredentialsCreated(
                                                UUID.randomUUID(),
                                                credentials.userId.value(),
                                                credentials.version,
                                                now,
                                                credentials.getRoles(),
                                                null,
                                                reason.strip()));

                return credentials;
        }

        private static void validateAuditInformation(
                        UserId performedBy,
                        String reason,
                        Instant now) {
                Objects.requireNonNull(
                                performedBy,
                                "Performed by is required");

                Objects.requireNonNull(
                                now,
                                "Operation date is required");

                if (reason == null || reason.isBlank()) {
                        throw new IllegalArgumentException(
                                        "Reason is required");
                }
        }

        private void registerEvent(DomainEventInterface event) {
                this.domainEvents.add(
                                Objects.requireNonNull(event, "Event is required"));
        }

        public UserId getUserId() {
                return userId;
        }

        public Instant getCreatedAt() {
                return createdAt;
        }

        public PasswordHash getPasswordHash() {
                return passwordHash;
        }

        public Set<Role> getRoles() {
                return Set.copyOf(this.roles);
        }

        public int getFailedAttempts() {
                return failedAttempts;
        }

        public Instant getLockedUntil() {
                return lockedUntil;
        }

        public Instant getPasswordChangedAt() {
                return passwordChangedAt;
        }

        public PasswordHash getTemporaryPasswordHash() {
                return temporaryPasswordHash;
        }

        public Instant getTemporaryPasswordExpiresAt() {
                return temporaryPasswordExpiresAt;
        }

        /**
         * Whether the user signed in with a temporary password and must choose
         * a new one before doing anything else.
         */
        public boolean isPasswordChangeRequired() {
                return passwordChangeRequired;
        }

        public boolean hasValidTemporaryPassword(Instant now) {
                Objects.requireNonNull(
                                now,
                                "Current date is required");

                return this.temporaryPasswordHash != null
                                && now.isBefore(this.temporaryPasswordExpiresAt);
        }

        public long getVersion() {
                return version;
        }

        public long getOriginalVersion() {
                return originalVersion;
        }

        public boolean hasRole(Role role) {
                Objects.requireNonNull(role, "Role is required");

                return this.roles.contains(role);
        }

        public boolean isLocked(Instant now) {
                Objects.requireNonNull(
                                now,
                                "Current date is required");

                return this.lockedUntil != null
                                && now.isBefore(this.lockedUntil);
        }

        public boolean isUnlocked(Instant now) {
                return !isLocked(now);
        }

        public boolean hasLockExpired(Instant now) {
                Objects.requireNonNull(
                                now,
                                "Current date is required");

                return this.lockedUntil != null
                                && !now.isBefore(this.lockedUntil);
        }

        public void assignRole(
                        Role role,
                        UserId performedBy,
                        String reason,
                        Instant now) {
                validateAuditInformation(performedBy, reason, now);

                Objects.requireNonNull(role, "Role is required");

                if (hasRole(role)) {
                        throw new BusinessException(
                                        ErrorCode.ROLE_ALREADY_ASSIGNED,
                                        "Role is already assigned: " + role.name());
                }

                this.roles.add(role);
                this.version++;

                registerEvent(
                                new RoleAssigned(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                role,
                                                performedBy,
                                                reason.strip()));

        }

        public void revokeRole(
                        Role role,
                        UserId performedBy,
                        String reason,
                        Instant now) {
                validateAuditInformation(performedBy, reason, now);

                Objects.requireNonNull(role, "Role is required");

                if (!hasRole(role)) {
                        throw new BusinessException(
                                        ErrorCode.ROLE_NOT_ASSIGNED,
                                        "Role is not assigned: " + role.name());
                }

                this.roles.remove(role);
                this.version++;

                registerEvent(
                                new RoleRevoked(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                role,
                                                performedBy,
                                                reason.strip()));

        }

        public Set<Permission> getPermissions() {
                return this.roles.stream()
                                .flatMap(role -> role.getPermissions().stream())
                                .collect(Collectors.toUnmodifiableSet());
        }

        public boolean hasPermission(Permission permission) {
                Objects.requireNonNull(
                                permission,
                                "Permission is required");

                return this.roles.stream()
                                .anyMatch(role -> role.hasPermission(permission));
        }

        public void changePassword(
                        PasswordHash newPasswordHash,
                        UserId performedBy,
                        String reason,
                        Instant now) {
                validateAuditInformation(performedBy, reason, now);

                Objects.requireNonNull(
                                newPasswordHash,
                                "New password hash is required");

                if (now.isBefore(this.passwordChangedAt)) {
                        throw new IllegalArgumentException(
                                        "Password change date cannot be in the past");
                }

                this.passwordHash = newPasswordHash;
                this.passwordChangedAt = now;
                this.temporaryPasswordHash = null;
                this.temporaryPasswordExpiresAt = null;
                this.passwordChangeRequired = false;
                this.version++;

                registerEvent(
                                new PasswordChanged(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                performedBy,
                                                reason.strip()));
        }

        /**
         * Issues a temporary password for a user who forgot theirs, replacing
         * any temporary password issued before. The current password keeps
         * working: whoever requests a reset cannot lock the owner out. The
         * request is anonymous, so the event carries no performer.
         */
        public void issueTemporaryPassword(
                        PasswordHash temporaryPasswordHash,
                        Instant expiresAt,
                        Instant now) {
                Objects.requireNonNull(
                                temporaryPasswordHash,
                                "Temporary password hash is required");

                Objects.requireNonNull(
                                expiresAt,
                                "Temporary password expiration is required");

                Objects.requireNonNull(
                                now,
                                "Current date is required");

                if (!expiresAt.isAfter(now)) {
                        throw new IllegalArgumentException(
                                        "Temporary password expiration must be in the future");
                }

                this.temporaryPasswordHash = temporaryPasswordHash;
                this.temporaryPasswordExpiresAt = expiresAt;
                this.version++;

                registerEvent(
                                new TemporaryPasswordIssued(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                expiresAt));
        }

        /**
         * Makes the temporary password the password, after the user signed in
         * with it, and requires them to change it. Advancing the password
         * change date invalidates every session created before.
         */
        public void activateTemporaryPassword(Instant now) {
                if (!hasValidTemporaryPassword(now)) {
                        throw new IllegalStateException(
                                        "No valid temporary password to activate");
                }

                if (now.isBefore(this.passwordChangedAt)) {
                        throw new IllegalArgumentException(
                                        "Password change date cannot be in the past");
                }

                this.passwordHash = this.temporaryPasswordHash;
                this.passwordChangedAt = now;
                this.temporaryPasswordHash = null;
                this.temporaryPasswordExpiresAt = null;
                this.passwordChangeRequired = true;
                this.version++;

                registerEvent(
                                new TemporaryPasswordActivated(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now));
        }

        public void registerFailedAttempt(
                        AuthenticationPolicy policy,
                        Instant now) {
                Objects.requireNonNull(
                                policy,
                                "Authentication policy is required");

                Objects.requireNonNull(
                                now,
                                "Current date is required");

                if (isLocked(now)) {
                        return;
                }

                if (hasLockExpired(now)) {
                        this.failedAttempts = 0;
                        this.lockedUntil = null;
                }

                this.failedAttempts++;

                if (this.failedAttempts >= policy.maxFailedAttempts()) {
                        this.lockedUntil = now.plus(policy.lockDuration());
                }

                this.version++;

                boolean shouldLock = this.failedAttempts >= policy.maxFailedAttempts();

                if (shouldLock) {
                        this.lockedUntil = now.plus(policy.lockDuration());
                }

                registerEvent(
                                new AuthenticationFailed(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                this.failedAttempts));

                if (shouldLock) {
                        registerEvent(
                                        new CredentialsLocked(
                                                        UUID.randomUUID(),
                                                        this.userId.value(),
                                                        this.version,
                                                        now,
                                                        this.failedAttempts,
                                                        this.lockedUntil));
                }
        }

        public void registerSuccessfulAuthentication(Instant now) {
                Objects.requireNonNull(
                                now,
                                "Current date is required");

                if (isLocked(now)) {
                        throw new IllegalStateException(
                                        "User credentials are locked");
                }

                if (this.failedAttempts == 0 && this.lockedUntil == null) {
                        return;
                }

                int previousFailedAttempts = this.failedAttempts;
                Instant previousLockedUntil = this.lockedUntil;

                this.failedAttempts = 0;
                this.lockedUntil = null;
                this.version++;

                registerEvent(
                                new AuthenticationStateReset(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                previousFailedAttempts,
                                                previousLockedUntil));

        }

        public void unlock(
                        UserId performedBy,
                        String reason,
                        Instant now) {
                validateAuditInformation(performedBy, reason, now);

                if (!isLocked(now)) {
                        throw new BusinessException(
                                        ErrorCode.CREDENTIALS_NOT_LOCKED,
                                        "User credentials are not locked");
                }

                int previousFailedAttempts = this.failedAttempts;
                Instant previousLockedUntil = this.lockedUntil;

                this.failedAttempts = 0;
                this.lockedUntil = null;
                this.version++;

                registerEvent(
                                new CredentialsUnlocked(
                                                UUID.randomUUID(),
                                                this.userId.value(),
                                                this.version,
                                                now,
                                                previousFailedAttempts,
                                                previousLockedUntil,
                                                performedBy,
                                                reason.strip()));
        }

        public List<DomainEventInterface> pullDomainEvents() {
                List<DomainEventInterface> events = List.copyOf(this.domainEvents);

                this.domainEvents.clear();

                return events;
        }

        public static UserCredentials rehydrate(
                        UserId userId,
                        PasswordHash passwordHash,
                        Set<Role> roles,
                        int failedAttempts,
                        Instant lockedUntil,
                        Instant passwordChangedAt,
                        PasswordHash temporaryPasswordHash,
                        Instant temporaryPasswordExpiresAt,
                        boolean passwordChangeRequired,
                        Instant createdAt,
                        long version) {
                return new UserCredentials(
                                userId,
                                passwordHash,
                                roles,
                                failedAttempts,
                                lockedUntil,
                                passwordChangedAt,
                                temporaryPasswordHash,
                                temporaryPasswordExpiresAt,
                                passwordChangeRequired,
                                createdAt,
                                version);
        }

}
