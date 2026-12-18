package com.northgate.simple.sync.mapper;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.quotation.common.entity.Quote;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Entity → event payload, field for field as the main backend's
 * QuoteIntegrationEventMapper and PolicyIntegrationEventMapper.
 */
public final class EventMapper {

    private EventMapper() {
    }

    public static Map<String, Object> quoteCreated(Quote q) {
        var p = new LinkedHashMap<String, Object>();
        p.put("businessName", q.businessName());
        p.put("businessType", q.businessType());
        p.put("insuredValue", q.insuredValue());
        p.put("annualPremium", q.annualPremium());
        p.put("currency", q.currency());
        p.put("startDate", q.startDate().toString());
        p.put("expiredAt", q.expiresAt().toString());
        p.put("status", "OPEN");
        p.put("reviewStatus", q.reviewStatus());
        p.put("marketId", q.marketId());
        p.put("marketVersion", q.marketVersion());
        p.put("createdBy", str(q.createdBy()));
        p.put("businessIdType", q.businessIdType());
        p.put("businessIdNumber", q.businessIdNumber());
        return p;
    }

    public static Map<String, Object> quoteReviewed(Quote q) {
        var p = new LinkedHashMap<String, Object>();
        p.put("reviewStatus", q.reviewStatus());
        p.put("reviewedBy", str(q.reviewedBy()));
        p.put("reviewReason", q.reviewReason());
        return p;
    }

    public static Map<String, Object> quoteIssued(Quote q) {
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(q.policyId()));
        p.put("status", "ISSUED");
        return p;
    }

    public static Map<String, Object> policyIssued(Policy policy, PolicyVersion first) {
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(policy.id()));
        p.put("quoteId", str(policy.quoteId()));
        p.put("policyNumber", policy.policyNumber());
        p.put("businessName", policy.businessName());
        p.put("businessType", policy.businessType());
        p.put("insuredValue", first.insuredValue());
        p.put("annualPremium", first.annualPremium());
        p.put("currency", policy.currency());
        p.put("startDate", policy.startDate().toString());
        p.put("endDate", policy.endDate().toString());
        p.put("versionNumber", 1L);
        p.put("marketId", policy.marketId());
        p.put("marketVersion", policy.marketVersion());
        p.put("issuedAt", policy.issuedAt().toString());
        p.put("issuedBy", str(policy.issuedBy()));
        p.put("reason", policy.issueReason());
        return p;
    }

    public static Map<String, Object> policyEndorsed(Policy policy, PolicyVersion previous, PolicyVersion next) {
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(policy.id()));
        p.put("versionNumber", (long) next.versionNumber());
        p.put("previousVersionNumber", (long) previous.versionNumber());
        p.put("previousInsuredValue", previous.insuredValue());
        p.put("newInsuredValue", next.insuredValue());
        p.put("previousAnnualPremium", previous.annualPremium());
        p.put("newAnnualPremium", next.annualPremium());
        p.put("currency", policy.currency());
        p.put("effectiveDate", next.effectiveDate().toString());
        p.put("performedBy", str(next.createdBy()));
        p.put("reason", next.reason());
        return p;
    }

    public static Map<String, Object> cancellationScheduled(Cancellation c) {
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(c.policyId()));
        p.put("cancellationId", str(c.id()));
        p.put("effectiveDate", c.effectiveDate().toString());
        p.put("requestedAt", c.requestedAt().toString());
        p.put("requestedBy", str(c.requestedBy()));
        p.put("reason", c.reason());
        return p;
    }

    public static Map<String, Object> endorsementWithdrawn(PolicyVersion c) {
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(c.policyId()));
        p.put("versionNumber", c.versionNumber());
        p.put("effectiveDate", c.effectiveDate().toString());
        p.put("withdrawnAt", c.withdrawnAt().toString());
        p.put("withdrawnBy", str(c.withdrawnBy()));
        p.put("withdrawalReason", c.withdrawalReason());
        return p;
    }

    public static Map<String, Object> cancellationWithdrawn(Cancellation c) {
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(c.policyId()));
        p.put("cancellationId", str(c.id()));
        p.put("effectiveDate", c.effectiveDate().toString());
        p.put("withdrawnAt", c.withdrawnAt().toString());
        p.put("withdrawnBy", str(c.withdrawnBy()));
        p.put("withdrawalReason", c.withdrawalReason());
        return p;
    }

    public static Map<String, Object> movementsRegistered(Movement m, long aggregateVersion) {
        var movement = new LinkedHashMap<String, Object>();
        movement.put("movementId", str(m.id()));
        movement.put("policyId", str(m.policyId()));
        movement.put("type", m.type());
        movement.put("amount", m.amount());
        movement.put("currency", m.currency());
        movement.put("effectiveDate", m.effectiveDate().toString());
        movement.put("createdAt", m.createdAt().toString());
        movement.put("performedBy", str(m.createdBy()));
        movement.put("reason", m.reason());
        movement.put("policyVersionNumber", m.policyVersionNumber() == null ? null : (long) m.policyVersionNumber());
        movement.put("cancellationId", str(m.cancellationId()));
        movement.put("relatedMovementId", str(m.relatedMovementId()));
        movement.put("aggregateVersion", aggregateVersion);
        var p = new LinkedHashMap<String, Object>();
        p.put("policyId", str(m.policyId()));
        p.put("movementCount", 1);
        p.put("movements", List.of(movement));
        return p;
    }

    private static String str(Object value) {
        return value == null ? null : value.toString();
    }
}
