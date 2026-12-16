package com.northgate.insurance.agent.internal.domain.aggregates;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.agent.api.models.AgentId;
import com.northgate.insurance.agent.internal.domain.enums.AgentStatus;
import com.northgate.insurance.agent.internal.domain.events.AgentActivated;
import com.northgate.insurance.agent.internal.domain.events.AgentCreated;
import com.northgate.insurance.agent.internal.domain.events.AgentDeactivated;
import com.northgate.insurance.agent.internal.domain.events.AgentPersonalInformationUpdated;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public class Agent {

    private final AgentId id;
    private final String username;
    private String firstName;
    private String lastName;
    private final String idNumber;
    private final Instant createdAt;

    private AgentStatus status;
    private long version;

    private final List<DomainEventInterface> domainEvents = new ArrayList<>();

    private Agent(AgentId id,
            String username,
            String firstName,
            String lastName,
            String idNumber,
            Instant createdAt,
            AgentStatus status,
            long version) {
        this.id = Objects.requireNonNull(id);
        this.username = validateRequired(username, "Username");
        this.firstName = validateRequired(firstName, "First name");
        this.lastName = validateRequired(lastName, "Last name");
        this.idNumber = validateRequired(
                idNumber,
                "ID Number");

        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Objects.requireNonNull(status);
        this.version = validateVersion(version);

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
            AgentId performedBy,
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

    public static Agent create(
            String username,
            String firstName,
            String lastName,
            AgentId performedBy,
            String documentNumber,
            String reason,
            Instant now) {
        Agent agent = new Agent(
                AgentId.generate(),
                username,
                firstName,
                lastName,
                documentNumber,
                now,
                AgentStatus.ACTIVE,
                1L);

        agent.registerEvent(
                new AgentCreated(
                        UUID.randomUUID(),
                        agent.id.value(),
                        agent.version,
                        now,
                        agent.username,
                        agent.firstName,
                        agent.lastName,
                        performedBy,
                        reason.strip())

        );
        return agent;

    }

    public AgentId getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getIdNumber() {
        return idNumber;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public AgentStatus getStatus() {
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

    public void updatePersonalInformation(
            String firstName,
            String lastName,
            String reason,
            AgentId performedBy,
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
                new AgentPersonalInformationUpdated(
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

    public void activate(AgentId performedBy,
            String reason,
            Instant now) {
        validateAuditInformation(performedBy, reason, now);
        if (isActive()) {
            throw new IllegalStateException(
                    "Agent is already active");
        }

        this.status = AgentStatus.ACTIVE;
        this.version++;

        registerEvent(
                new AgentActivated(
                        UUID.randomUUID(),
                        this.id.value(),
                        this.version,
                        now,
                        performedBy,
                        reason.strip()));

    }

    public void deactivate(AgentId performedBy,
            String reason,
            Instant now) {
        validateAuditInformation(performedBy, reason, now);
        if (isInactive()) {
            throw new IllegalStateException(
                    "Agent is already inactive");
        }

        this.status = AgentStatus.INACTIVE;
        this.version++;
        registerEvent(
                new AgentDeactivated(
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

    public static Agent rehydrate(
            AgentId id,
            String username,
            String firstName,
            String lastName,
            String documentNumber,
            Instant createdAt,
            AgentStatus status,
            long version) {
        return new Agent(
                id,
                username,
                firstName,
                lastName,
                documentNumber,
                createdAt,
                status,
                version);
    }
}
