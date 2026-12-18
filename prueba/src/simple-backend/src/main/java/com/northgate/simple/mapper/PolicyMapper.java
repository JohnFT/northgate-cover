package com.northgate.simple.mapper;

import static com.northgate.simple.mapper.Rows.date;
import static com.northgate.simple.mapper.Rows.instant;
import static com.northgate.simple.mapper.Rows.uuid;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.simple.bean.entity.Cancellation;
import com.northgate.simple.bean.entity.Policy;
import com.northgate.simple.bean.entity.PolicyVersion;
import com.northgate.simple.bean.model.PolicyRow;
import com.northgate.simple.bean.response.CancellationResponse;
import com.northgate.simple.bean.response.MoneyResponse;
import com.northgate.simple.bean.response.PolicyDetailResponse;
import com.northgate.simple.bean.response.PolicyResponse;
import com.northgate.simple.bean.response.PolicyVersionResponse;

/** policies / policy_versions / cancellations rows ↔ beans ↔ responses. */
public final class PolicyMapper {

    public static final RowMapper<Policy> ROW = (rs, n) -> new Policy(
            uuid(rs, "id"), rs.getString("policy_number"), uuid(rs, "quote_id"), rs.getString("business_name"),
            rs.getString("business_type"), rs.getString("currency"), rs.getString("market_id"),
            rs.getInt("market_version"), date(rs, "start_date"), date(rs, "end_date"), instant(rs, "issued_at"),
            uuid(rs, "issued_by"), rs.getString("issue_reason"), rs.getString("origin"));

    public static final RowMapper<PolicyRow> LISTED = (rs, n) -> new PolicyRow(ROW.mapRow(rs, n),
            rs.getString("status"), rs.getBigDecimal("current_insured_value"),
            rs.getBigDecimal("current_annual_premium"), date(rs, "cancellation_date"));

    public static final RowMapper<PolicyVersion> VERSION = (rs, n) -> new PolicyVersion(
            uuid(rs, "policy_id"), rs.getInt("version_number"), rs.getBigDecimal("insured_value"),
            rs.getBigDecimal("annual_premium"), date(rs, "effective_date"), rs.getString("reason"),
            instant(rs, "created_at"), uuid(rs, "created_by"));

    public static final RowMapper<Cancellation> CANCELLATION = (rs, n) -> new Cancellation(
            uuid(rs, "id"), uuid(rs, "policy_id"), date(rs, "effective_date"), rs.getString("reason"),
            instant(rs, "requested_at"), uuid(rs, "requested_by"), instant(rs, "withdrawn_at"),
            uuid(rs, "withdrawn_by"), rs.getString("withdrawal_reason"));

    private PolicyMapper() {
    }

    public static PolicyResponse toResponse(PolicyRow row, Map<UUID, String> names) {
        Policy p = row.policy();
        return new PolicyResponse(p.id(), p.policyNumber(), p.quoteId(), p.businessName(), p.businessType(),
                row.status(), p.startDate(), p.endDate(), money(row.insuredValue(), p.currency()),
                money(row.annualPremium(), p.currency()), row.scheduledCancellationDate(), p.issuedAt(),
                names.get(p.issuedBy()), p.marketId(), p.marketVersion(), p.origin());
    }

    public static PolicyDetailResponse toDetail(PolicyRow row, List<PolicyVersion> versions, Cancellation latest,
            String cancellationStatus, Map<UUID, String> names) {
        String currency = row.policy().currency();
        var versionResponses = versions.stream()
                .map(v -> new PolicyVersionResponse(v.versionNumber(), money(v.insuredValue(), currency),
                        money(v.annualPremium(), currency), v.effectiveDate(), v.reason(), v.createdAt()))
                .toList();
        var cancellation = latest == null ? null
                : new CancellationResponse(latest.id(), latest.effectiveDate(), cancellationStatus, latest.reason(),
                        latest.requestedAt(), latest.withdrawnAt(), latest.withdrawalReason());
        return new PolicyDetailResponse(toResponse(row, names), versionResponses, cancellation);
    }

    private static MoneyResponse money(java.math.BigDecimal amount, String currency) {
        return amount == null ? null : new MoneyResponse(amount, currency);
    }
}
