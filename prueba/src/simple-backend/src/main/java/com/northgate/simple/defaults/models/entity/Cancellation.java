package com.northgate.simple.defaults.models.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cancellations")
public class Cancellation {

    @Id
    private UUID id;
    private UUID policyId;
    private LocalDate effectiveDate;
    private String reason;
    private Instant requestedAt;
    private UUID requestedBy;
    private Instant withdrawnAt;
    private UUID withdrawnBy;
    private String withdrawalReason;

    protected Cancellation() {
    }

    public Cancellation(UUID id, UUID policyId, LocalDate effectiveDate, String reason, Instant requestedAt,
            UUID requestedBy, Instant withdrawnAt, UUID withdrawnBy, String withdrawalReason) {
        this.id = id;
        this.policyId = policyId;
        this.effectiveDate = effectiveDate;
        this.reason = reason;
        this.requestedAt = requestedAt;
        this.requestedBy = requestedBy;
        this.withdrawnAt = withdrawnAt;
        this.withdrawnBy = withdrawnBy;
        this.withdrawalReason = withdrawalReason;
    }

    /** First withdrawal wins; later ones are ignored. */
    public void withdraw(Instant at, UUID by, String reason) {
        if (withdrawnAt == null) {
            this.withdrawnAt = at;
            this.withdrawnBy = by;
            this.withdrawalReason = reason;
        }
    }

    public boolean withdrawn() {
        return withdrawnAt != null;
    }

    public UUID id() { return id; }
    public UUID policyId() { return policyId; }
    public LocalDate effectiveDate() { return effectiveDate; }
    public String reason() { return reason; }
    public Instant requestedAt() { return requestedAt; }
    public UUID requestedBy() { return requestedBy; }
    public Instant withdrawnAt() { return withdrawnAt; }
    public UUID withdrawnBy() { return withdrawnBy; }
    public String withdrawalReason() { return withdrawalReason; }
}
