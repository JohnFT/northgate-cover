package com.northgate.insurance.ledger.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.northgate.insurance.ledger.api.models.MovementType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Immutable
@Table(name = "premium_movements", schema = "write_model")
public class PremiumMovementEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_id", nullable = false, updatable = false)
    private UUID policyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 30)
    private MovementType type;

    @Column(name = "amount", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "effective_date", nullable = false, updatable = false)
    private LocalDate effectiveDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "performed_by", nullable = false, updatable = false)
    private UUID performedBy;

    @Column(name = "reason", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "policy_version_number", updatable = false)
    private Long policyVersionNumber;

    @Column(name = "cancellation_id", updatable = false)
    private UUID cancellationId;

    @Column(name = "related_movement_id", updatable = false)
    private UUID relatedMovementId;

    @Column(name = "aggregate_version", nullable = false, updatable = false)
    private long aggregateVersion;

    protected PremiumMovementEntity() {
    }

    public PremiumMovementEntity(
            UUID id,
            UUID policyId,
            MovementType type,
            BigDecimal amount,
            String currency,
            LocalDate effectiveDate,
            Instant createdAt,
            UUID performedBy,
            String reason,
            Long policyVersionNumber,
            UUID cancellationId,
            UUID relatedMovementId,
            long aggregateVersion) {

        this.id = id;
        this.policyId = policyId;
        this.type = type;
        this.amount = amount;
        this.currency = currency;
        this.effectiveDate = effectiveDate;
        this.createdAt = createdAt;
        this.performedBy = performedBy;
        this.reason = reason;
        this.policyVersionNumber = policyVersionNumber;
        this.cancellationId = cancellationId;
        this.relatedMovementId = relatedMovementId;
        this.aggregateVersion = aggregateVersion;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPolicyId() {
        return policyId;
    }

    public MovementType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getPerformedBy() {
        return performedBy;
    }

    public String getReason() {
        return reason;
    }

    public Long getPolicyVersionNumber() {
        return policyVersionNumber;
    }

    public UUID getCancellationId() {
        return cancellationId;
    }

    public UUID getRelatedMovementId() {
        return relatedMovementId;
    }

    public long getAggregateVersion() {
        return aggregateVersion;
    }
}