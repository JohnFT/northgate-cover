package com.northgate.simple.ledger.common.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Premium ledger entry: insert only, corrections are compensating movements. */
@Entity
@Immutable
@Table(name = "premium_movements")
public class Movement {

    @Id
    private UUID id;
    private UUID policyId;
    private String type;
    private BigDecimal amount;
    private String currency;
    private LocalDate effectiveDate;
    private Integer policyVersionNumber;
    private UUID cancellationId;
    private UUID relatedMovementId;
    private String reason;
    private Instant createdAt;
    private UUID createdBy;
    private long aggregateVersion = 1;

    protected Movement() {
    }

    public Movement(UUID id, UUID policyId, String type, BigDecimal amount, String currency, LocalDate effectiveDate,
            Integer policyVersionNumber, UUID cancellationId, UUID relatedMovementId, String reason,
            Instant createdAt, UUID createdBy) {
        this.id = id;
        this.policyId = policyId;
        this.type = type;
        this.amount = amount;
        this.currency = currency;
        this.effectiveDate = effectiveDate;
        this.policyVersionNumber = policyVersionNumber;
        this.cancellationId = cancellationId;
        this.relatedMovementId = relatedMovementId;
        this.reason = reason;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
    }

    /** Set before saving: the policy's aggregate version that recorded this movement. */
    public Movement atAggregateVersion(long aggregateVersion) {
        this.aggregateVersion = aggregateVersion;
        return this;
    }

    public UUID id() { return id; }
    public UUID policyId() { return policyId; }
    public String type() { return type; }
    public BigDecimal amount() { return amount; }
    public String currency() { return currency; }
    public LocalDate effectiveDate() { return effectiveDate; }
    public Integer policyVersionNumber() { return policyVersionNumber; }
    public UUID cancellationId() { return cancellationId; }
    public UUID relatedMovementId() { return relatedMovementId; }
    public String reason() { return reason; }
    public Instant createdAt() { return createdAt; }
    public UUID createdBy() { return createdBy; }
    public long aggregateVersion() { return aggregateVersion; }
}
