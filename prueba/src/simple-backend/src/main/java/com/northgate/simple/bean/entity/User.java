package com.northgate.simple.bean.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

    @Id
    private UUID id;
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private String passwordHash;
    /** Comma separated: ADMIN,AGENT,UNDERWRITER. */
    private String roles;
    private boolean active;
    private boolean mustChangePassword;
    private Instant createdAt;

    protected User() {
    }

    public User(UUID id, String username, String email, String firstName, String lastName, String passwordHash,
            String roles, boolean active, boolean mustChangePassword, Instant createdAt) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
        this.passwordHash = passwordHash;
        this.roles = roles;
        this.active = active;
        this.mustChangePassword = mustChangePassword;
        this.createdAt = createdAt;
    }

    public void changePassword(String hash, boolean mustChange) {
        this.passwordHash = hash;
        this.mustChangePassword = mustChange;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    public UUID id() { return id; }
    public String username() { return username; }
    public String email() { return email; }
    public String firstName() { return firstName; }
    public String lastName() { return lastName; }
    public String passwordHash() { return passwordHash; }
    public String roles() { return roles; }
    public boolean active() { return active; }
    public boolean mustChangePassword() { return mustChangePassword; }
    public Instant createdAt() { return createdAt; }
}
