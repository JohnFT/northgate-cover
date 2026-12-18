package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellationView;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PolicyCancellation", description = "Latest cancellation request")
public record PolicyCancellationResponse(
        UUID cancellationId,
        @Schema(description = "SCHEDULED or WITHDRAWN as stored; EFFECTIVE derived from the effective date",
                allowableValues = { "SCHEDULED", "EFFECTIVE", "WITHDRAWN" }) String status,
        @Schema(example = "2027-09-01") LocalDate effectiveDate,
        Instant requestedAt,
        UUID requestedBy,
        String reason,
        @Schema(nullable = true) Instant withdrawnAt,
        @Schema(nullable = true) UUID withdrawnBy,
        @Schema(nullable = true) String withdrawalReason) {

    public static PolicyCancellationResponse of(PolicyCancellationView view) {
        return view == null ? null
                : new PolicyCancellationResponse(
                        view.cancellationId(),
                        view.status().name(),
                        view.effectiveDate(),
                        view.requestedAt(),
                        view.requestedBy(),
                        view.reason(),
                        view.withdrawnAt(),
                        view.withdrawnBy(),
                        view.withdrawalReason());
    }
}
