package com.northgate.insurance.user.internal.domain.aggregates;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.DocumentType;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.domain.enums.UserStatus;
import com.northgate.insurance.user.internal.domain.events.UserActivated;
import com.northgate.insurance.user.internal.domain.events.UserCreated;
import com.northgate.insurance.user.internal.domain.events.UserDeactivated;
import com.northgate.insurance.user.internal.domain.events.UserPersonalInformationUpdated;

public class User {

    private static final int MAX_EMAIL_LENGTH = 254;

    private final UserId id;
    private final String username;
    private final String email;
    private String firstName;
    private String lastName;
    /** Null for users created before document types existed, and for the bootstrap administrator. */
    private final DocumentType idType;
    private final String idNumber;
    private final Instant createdAt;

    private UserStatus status;
    private long version;

    private final List<DomainEventInterface> domainEvents = new ArrayList<>();
    private final long originalVersion;

    private User(UserId id,
            String username,
            String email,
            String firstName,
            String lastName,
            DocumentType idType,
            String idNumber,
            Instant createdAt,
            UserStatus status,
            long version) {
        this.id = Objects.requireNonNull(id);
        this.idType = idType;
        this.username = validateRequired(username, "Username");
        this.email = normalizeEmail(email);
        this.firstName = validateRequired(firstName, "First name");
        this.lastName = validateRequired(lastName, "Last name");
        this.idNumber = validateRequired(
                idNumber,
                "ID Number");

        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Objects.requireNonNull(status);
        this.version = validateVersion(version);
        this.originalVersion = version;

    }

    private static long validateVersion(long version) {
        if (version < 1) {
            throw new IllegalArgumentException(
                    "Version must be greater than or equal to 1");
        }

        return version;
    }

    private void registerEvent(DomainEventInterface event) {
        this.domainEvents.add(
                Objects.requireNonNull(event));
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

        validateRequired(reason, "Reason");
    }

    private static String validateRequired(
            String value,
            String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " is required");
        }

        return value.strip();
    }

    /**
     * Normalizes an email address the way it is stored: trimmed and
     * lower-cased. Returns {@code null} for a missing address, which existing
     * users may have.
     *
     * @throws IllegalArgumentException if the address is not of the form
     *                                  {@code local@domain}
     */
    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }

        String normalized = email.strip().toLowerCase(Locale.ROOT);
        int at = normalized.indexOf('@');

        if (normalized.length() > MAX_EMAIL_LENGTH
                || at < 1
                || at != normalized.lastIndexOf('@')
                || at == normalized.length() - 1
                || normalized.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("Email is invalid");
        }

        return normalized;
    }

    /**
     * Creates a user on behalf of the system (no human actor), such as the
     * initial administrator provisioned at startup. The creation event carries
     * no performer and is audited as {@code SYSTEM}.
     */
    public static User createBySystem(
            String username,
            String email,
            String firstName,
            String lastName,
            String documentNumber,
            String reason,
            Instant now) {

        Objects.requireNonNull(now, "Operation date is required");
        validateRequired(reason, "Reason");

        return create(
                username,
                email,
                firstName,
                lastName,
                null,
                null,
                documentNumber,
                reason,
                now);
    }

    public static User create(
            String username,
            String email,
            String firstName,
            String lastName,
            UserId performedBy,
            DocumentType idType,
            String documentNumber,
            String reason,
            Instant now) {
        User user = new User(
                UserId.generate(),
                username,
                email,
                firstName,
                lastName,
                idType,
                documentNumber,
                now,
                UserStatus.ACTIVE,
                1L);

        user.registerEvent(
                new UserCreated(
                        UUID.randomUUID(),
                        user.id.value(),
                        user.version,
                        now,
                        user.username,
                        user.firstName,
                        user.lastName,
                        performedBy,
                        reason.strip())

        );
        return user;

    }

    public UserId getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    /** The normalized email address, or {@code null} if the user has none. */
    public String getEmail() {
        return email;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public DocumentType getIdType() {
        return idType;
    }

    public String getIdNumber() {
        return idNumber;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UserStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public boolean isActive() {
        return status.isActive();
    }

    public boolean isInactive() {
        return status.isInactive();
    }

    public long getOriginalVersion() {
        return originalVersion;
    }

    public void updatePersonalInformation(
            String firstName,
            String lastName,
            String reason,
            UserId performedBy,
            Instant now) {
        String validatedFirstName = validateRequired(
                firstName,
                "First name");

        String validatedLastName = validateRequired(
                lastName,
                "Last name");

        if (this.firstName.equals(validatedFirstName)
                && this.lastName.equals(validatedLastName)) {
            return;
        }

        String previousFirstName = this.firstName;
        String previousLastName = this.lastName;

        this.firstName = validatedFirstName;
        this.lastName = validatedLastName;
        this.version++;

        registerEvent(
                new UserPersonalInformationUpdated(
                        UUID.randomUUID(),
                        this.id.value(),
                        this.version,
                        now,
                        previousFirstName,
                        previousLastName,
                        this.firstName,
                        this.lastName,
                        performedBy,
                        reason.strip()));
    }

    public void activate(UserId performedBy,
            String reason,
            Instant now) {
        validateAuditInformation(performedBy, reason, now);
        if (isActive()) {
            throw new BusinessException(
                    ErrorCode.USER_ALREADY_ACTIVE,
                    "User is already active");
        }

        this.status = UserStatus.ACTIVE;
        this.version++;

        registerEvent(
                new UserActivated(
                        UUID.randomUUID(),
                        this.id.value(),
                        this.version,
                        now,
                        performedBy,
                        reason.strip()));

    }

    public void deactivate(UserId performedBy,
            String reason,
            Instant now) {
        validateAuditInformation(performedBy, reason, now);
        if (isInactive()) {
            throw new BusinessException(
                    ErrorCode.USER_ALREADY_INACTIVE,
                    "User is already inactive");
        }

        this.status = UserStatus.INACTIVE;
        this.version++;
        registerEvent(
                new UserDeactivated(
                        UUID.randomUUID(),
                        this.id.value(),
                        this.version,
                        now,
                        performedBy,
                        reason.strip()));

    }

    public List<DomainEventInterface> pullDomainEvents() {
        List<DomainEventInterface> events = List.copyOf(this.domainEvents);

        this.domainEvents.clear();

        return events;
    }

    public static User rehydrate(
            UserId id,
            String username,
            String email,
            String firstName,
            String lastName,
            DocumentType idType,
            String documentNumber,
            Instant createdAt,
            UserStatus status,
            long version) {
        return new User(
                id,
                username,
                email,
                firstName,
                lastName,
                idType,
                documentNumber,
                createdAt,
                status,
                version);
    }
}
