package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PolicyVersion", description = "Immutable contractual version of a policy")
public record PolicyVersionResponse(
        @Schema(example = "2") long versionNumber,
        @Schema(example = "1", nullable = true) Long previousVersionNumber,
        MoneyResponse insuredValue,
        MoneyResponse annualPremium,
        @Schema(description = "First day the version is in force", example = "2027-06-01") LocalDate effectiveDate,
        Instant createdAt,
        UUID createdBy,
        String reason,
        @Schema(description = "Policy aggregate version that created this version", example = "2")
        long aggregateVersion, Instant withdrawnAt, UUID withdrawnBy, String withdrawalReason) {

    public static PolicyVersionResponse of(PolicyVersionRecord record) {
        return new PolicyVersionResponse(
                record.versionNumber(),
                record.previousVersionNumber(),
                MoneyResponse.of(record.insuredValue()),
                MoneyResponse.of(record.annualPremium()),
                record.effectiveDate(),
                record.createdAt(),
                record.createdBy(),
                record.reason(),
                record.aggregateVersion(), record.withdrawnAt(), record.withdrawnBy(), record.withdrawalReason());
    }
}
