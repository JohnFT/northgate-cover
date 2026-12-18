package com.northgate.simple.identity.common.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A user of the main backend's table, shared by both systems. */
@Entity
@Table(schema = "write_model", name = "users")
public class User {

    @Id
    private UUID id;
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private String idType;
    private String idNumber;
    /** ACTIVE or INACTIVE. */
    private String status;
    private Instant createdAt;
    private long version;
    private long persistenceVersion;

    protected User() {
    }

    public User(UUID id, String username, String email, String firstName, String lastName, String idType,
            String idNumber, Instant createdAt) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
        this.idType = idType;
        this.idNumber = idNumber;
        this.status = "ACTIVE";
        this.createdAt = createdAt;
        this.version = 1;
        this.persistenceVersion = 0;
    }

    public void setActive(boolean active) {
        this.status = active ? "ACTIVE" : "INACTIVE";
        version++;
        persistenceVersion++;
    }

    public boolean active() {
        return "ACTIVE".equals(status);
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    public UUID id() { return id; }
    public String username() { return username; }
    public String email() { return email; }
    public String firstName() { return firstName; }
    public String lastName() { return lastName; }
    public String idType() { return idType; }
    public String idNumber() { return idNumber; }
    public Instant createdAt() { return createdAt; }
}
