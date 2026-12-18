package com.northgate.insurance.policy.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cancellation_requests", schema = "write_model")
public class CancellationRequestEntity {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_id", nullable = false, updatable = false)
    private UUID policyId;

    @Column(name = "effective_date", nullable = false, updatable = false)
    private LocalDate effectiveDate;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "requested_by", nullable = false, updatable = false)
    private UUID requestedBy;

    @Column(name = "reason", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "withdrawn_by")
    private UUID withdrawnBy;

    @Column(name = "withdrawal_reason", columnDefinition = "TEXT")
    private String withdrawalReason;

    protected CancellationRequestEntity() {
    }

    public CancellationRequestEntity(
            UUID id,
            UUID policyId,
            LocalDate effectiveDate,
            Instant requestedAt,
            UUID requestedBy,
            String reason) {

        this.id = Objects.requireNonNull(id);
        this.policyId = Objects.requireNonNull(policyId);
        this.effectiveDate = Objects.requireNonNull(effectiveDate);
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.requestedBy = Objects.requireNonNull(requestedBy);
        this.reason = Objects.requireNonNull(reason);
    }

    public void registerWithdrawal(
            Instant withdrawnAt,
            UUID withdrawnBy,
            String withdrawalReason) {

        if (isWithdrawn()) {
            throw new IllegalStateException(
                    "Cancellation has already been withdrawn");
        }

        Objects.requireNonNull(withdrawnAt);
        Objects.requireNonNull(withdrawnBy);
        Objects.requireNonNull(withdrawalReason);

        if (withdrawnAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException(
                    "Withdrawal cannot precede cancellation request");
        }

        if (withdrawalReason.isBlank()) {
            throw new IllegalArgumentException(
                    "Withdrawal reason is required");
        }

        this.withdrawnAt = withdrawnAt;
        this.withdrawnBy = withdrawnBy;
        this.withdrawalReason = withdrawalReason.strip();
    }

    public boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPolicyId() {
        return policyId;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public String getReason() {
        return reason;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public UUID getWithdrawnBy() {
        return withdrawnBy;
    }

    public String getWithdrawalReason() {
        return withdrawalReason;
    }
}