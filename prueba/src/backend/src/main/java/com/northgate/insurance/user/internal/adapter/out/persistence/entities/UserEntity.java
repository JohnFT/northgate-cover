package com.northgate.insurance.user.internal.adapter.out.persistence.entities;

import com.northgate.insurance.user.api.models.DocumentType;
import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.user.internal.domain.enums.UserStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "users", schema = "write_model")
public class UserEntity {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String username;

    @Column(unique = true, length = 254)
    private String email;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Enumerated(EnumType.STRING)
    @Column(name = "id_type", length = 20, updatable = false)
    private DocumentType idType;

    @Column(name = "id_number", nullable = false, unique = true, length = 50)
    private String idNumber;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "version", nullable = false)
    private long version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    @Version
    @Column(name = "persistence_version", nullable = false)
    private Long persistenceVersion;

    public UserEntity(
            UUID id,
            String username,
            String email,
            String firstName,
            String lastName,
            DocumentType idType,
            String idNumber,
            UserStatus status,
            Instant createdAt,
            long version) {

        this.id = id;
        this.username = username;
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
        this.idType = idType;
        this.idNumber = idNumber;
        this.status = status;
        this.createdAt = createdAt;
        this.version = version;
    }

    protected UserEntity() {
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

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

    public long getVersion() {
        return version;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Long getPersistenceVersion() {
        return persistenceVersion;
    }

    public void update(
            String firstName,
            String lastName,
            UserStatus status,
            long version) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.status = status;
        this.version = version;
    }
}
