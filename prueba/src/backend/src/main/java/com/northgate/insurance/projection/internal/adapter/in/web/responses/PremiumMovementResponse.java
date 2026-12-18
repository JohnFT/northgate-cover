package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementRecord;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PremiumMovement", description = "Immutable ledger movement. Charges are positive, refunds negative. "
        + "Corrections are new compensating movements, never edits.")
public record PremiumMovementResponse(
        UUID movementId,
        @Schema(allowableValues = { "ISSUE", "ENDORSEMENT", "CANCELLATION", "CANCELLATION_REVERSAL", "ENDORSEMENT_REVERSAL", "ADJUSTMENT" })
        String type,
        @Schema(description = "Signed amount (actual-day proration, inclusive dates)") MoneyResponse amount,
        LocalDate effectiveDate,
        Instant createdAt,
        UUID performedBy,
        String reason,
        @Schema(description = "Policy version the movement belongs to, if any", nullable = true) Long policyVersionNumber,
        @Schema(nullable = true) UUID cancellationId,
        @Schema(description = "Movement compensated or reversed by this one", nullable = true) UUID relatedMovementId,
        long aggregateVersion) {

    public static PremiumMovementResponse of(PremiumMovementRecord record) {
        return new PremiumMovementResponse(
                record.movementId(),
                record.type().name(),
                MoneyResponse.of(record.amount()),
                record.effectiveDate(),
                record.createdAt(),
                record.performedBy(),
                record.reason(),
                record.policyVersionNumber(),
                record.cancellationId(),
                record.relatedMovementId(),
                record.aggregateVersion());
    }
}
