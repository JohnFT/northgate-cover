package com.northgate.insurance.quotation.internal.application.mappers;

import java.util.HashMap;
import java.util.Map;

import com.northgate.insurance.quotation.internal.domain.events.QuoteApproved;
import com.northgate.insurance.quotation.internal.domain.events.QuoteCreated;
import com.northgate.insurance.quotation.internal.domain.events.QuoteIssued;
import com.northgate.insurance.quotation.internal.domain.events.QuoteRejected;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public class QuoteAuditEventMapper implements AuditEventMapperInterface {
    @Override
    public AuditEvent map(DomainEventInterface event) {
        return switch (event) {
            case QuoteCreated created -> mapCreated(created);
            case QuoteApproved approved -> mapApproved(approved);
            case QuoteRejected rejected -> mapRejected(rejected);
            case QuoteIssued issued -> mapIssued(issued);
            default -> throw new IllegalArgumentException(
                    "Unsupported quote event: " + event.eventType());
        };
    }

    private AuditEvent mapCreated(QuoteCreated event) {

        var payload = new HashMap<String, String>(Map.of(
                        "insuredValue",
                        event.insuredValue().amount().toPlainString(),

                        "annualPremium",
                        event.annualPremium().amount().toPlainString(),

                        "currency",
                        event.annualPremium().currency().getCurrencyCode(),

                        "startDate",
                        event.startDate().toString(),

                        "expiredAt",
                        event.expiredAt().toString(),

                        "reviewStatus",
                        event.reviewStatus().name(),

                        "marketId",
                        event.marketId(),

                        "marketVersion",
                        String.valueOf(event.marketVersion())));
        var identification = event.businessInformation().identification();
        if (identification != null) {
            payload.put("businessIdType", identification.type().name());
            payload.put("businessIdNumber", identification.number());
        }
        return new AuditEvent(
                event.eventId(),
                "Quote",
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventType(),
                "USER:" + event.createdBy().value(),
                event.reason(),
                event.occurredAt(),
                payload);
    }

    private AuditEvent mapApproved(QuoteApproved event) {

        return new AuditEvent(
                event.eventId(),
                "Quote",
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventType(),
                "USER:" + event.approvedBy().value(),
                event.reason(),
                event.occurredAt(),
                Map.of(
                        "previousReviewStatus", "PENDING",
                        "reviewStatus", event.reviewStatus().name()));
    }

    private AuditEvent mapRejected(QuoteRejected event) {

        return new AuditEvent(
                event.eventId(),
                "Quote",
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventType(),
                "USER:" + event.rejectedBy().value(),
                event.reason(),
                event.occurredAt(),
                Map.of(
                        "previousReviewStatus", "PENDING",
                        "reviewStatus", event.reviewStatus().name()));
    }

    private AuditEvent mapIssued(QuoteIssued event) {

        return new AuditEvent(
                event.eventId(),
                "Quote",
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventType(),
                "USER:" + event.issuedBy().value(),
                event.reason(),
                event.occurredAt(),
                Map.of(
                        "previousStatus", "OPEN",
                        "status", event.status().name(),
                        "policyId", event.policyId().toString()));
    }
}
