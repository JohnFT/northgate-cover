package com.northgate.insurance.policy.internal.domain.entities;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import com.northgate.insurance.policy.internal.domain.models.CancellationStatus;
import com.northgate.insurance.policy.internal.domain.valuobjects.CancellationId;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

public final class CancellationRequest {

    private final CancellationId id;
    private final LocalDate effectiveDate;
    private final Instant requestedAt;
    private final UserId requestedBy;
    private final String reason;

    private Instant withdrawnAt;
    private UserId withdrawnBy;
    private String withdrawalReason;

    public CancellationRequest(CancellationId id, LocalDate effectiveDate, Instant requestedAt, UserId requestedBy,
            String reason, Instant withdrawnAt, UserId withdrawnBy, String withdrawalReason) {
        this.id = id;
        this.effectiveDate = Objects.requireNonNull(effectiveDate);
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.requestedBy = Objects.requireNonNull(requestedBy);
        this.reason = reason;

        this.withdrawnAt = withdrawnAt;
        this.withdrawnBy = withdrawnBy;
        this.withdrawalReason = withdrawalReason == null
                ? null
                : validateReason(withdrawalReason);

    }

    public static CancellationRequest creat(LocalDate effectiveDate,
            UserId requestedBy,
            String reason,
            LocalDate today,
            Instant now) {
        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(today);

        if (effectiveDate.isBefore(today)) {
            throw new BusinessException(
                    ErrorCode.INVALID_EFFECTIVE_DATE,
                    "Cancellation effective date cannot be in the past");
        }
        return new CancellationRequest(
                CancellationId.generate(),
                effectiveDate,
                now,
                requestedBy,
                reason,
                null,
                null,
                null);

    }

    public void withdraw(UserId withdrawnBy, String reason, LocalDate today, Instant now) {
        Objects.requireNonNull(today);
        Objects.requireNonNull(now);
        Objects.requireNonNull(withdrawnBy);

        String validatedReason = validateReason(reason);

        switch (getStatus(today)) {

            case SCHEDULED -> {
                // Withdrawal allowed strictly before the effective date.
            }

            case EFFECTIVE -> throw new BusinessException(
                    ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    "Cancellation cannot be withdrawn on or after its effective date");

            case WITHDRAWN -> throw new BusinessException(
                    ErrorCode.CANCELLATION_NOT_SCHEDULED,
                    "Cancellation has already been withdrawn");
        }

        if (now.isBefore(requestedAt)) {
            throw new IllegalArgumentException(
                    "Withdrawal cannot precede the cancellation request");
        }

        this.withdrawnAt = now;
        this.withdrawnBy = withdrawnBy;
        this.withdrawalReason = validatedReason;
    }

    public CancellationStatus getStatus(LocalDate today) {
        Objects.requireNonNull(today);

        if (withdrawnBy != null) {
            return CancellationStatus.WITHDRAWN;
        }

        if (!today.isBefore(effectiveDate)) {
            return CancellationStatus.EFFECTIVE;
        }

        return CancellationStatus.SCHEDULED;
    }

    public boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    public boolean isEffective(LocalDate today) {
        return getStatus(today) == CancellationStatus.EFFECTIVE;
    }

    public boolean isScheduled(LocalDate today) {
        return getStatus(today) == CancellationStatus.SCHEDULED;
    }

    private void validateState() {
        boolean hasWithdrawalInformation = withdrawnAt != null || withdrawnBy != null || withdrawalReason != null;

        boolean hasCompleteWithdrawalInformation = withdrawnAt != null
                && withdrawnBy != null
                && withdrawalReason != null;

        if (hasWithdrawalInformation
                && !hasCompleteWithdrawalInformation) {

            throw new IllegalArgumentException(
                    "Incomplete withdrawal information");
        }

        if (withdrawnAt != null
                && withdrawnAt.isBefore(requestedAt)) {

            throw new IllegalArgumentException(
                    "Withdrawal cannot precede the cancellation request");
        }

    }

    private static String validateReason(String reason) {
        Objects.requireNonNull(reason);

        String normalizedReason = reason.strip();

        if (normalizedReason.isBlank()) {
            throw new IllegalArgumentException("Reason must no be blank");
        }

        return normalizedReason;
    }

    public CancellationRequest copy() {

        return CancellationRequest.rehydrate(
                id,
                effectiveDate,
                requestedAt,
                requestedBy,
                reason,
                withdrawnAt,
                withdrawnBy,
                withdrawalReason);
    }

    public static CancellationRequest rehydrate(
            CancellationId id,
            LocalDate effectiveDate,
            Instant requestedAt,
            UserId requestedBy,
            String reason,
            Instant withdrawnAt,
            UserId withdrawnBy,
            String withdrawalReason) {

        return new CancellationRequest(
                id,
                effectiveDate,
                requestedAt,
                requestedBy,
                reason,
                withdrawnAt,
                withdrawnBy,
                withdrawalReason);
    }

    public CancellationId getId() {
        return id;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public UserId getRequestedBy() {
        return requestedBy;
    }

    public String getReason() {
        return reason;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public UserId getWithdrawnBy() {
        return withdrawnBy;
    }

    public String getWithdrawalReason() {
        return withdrawalReason;
    }

}
