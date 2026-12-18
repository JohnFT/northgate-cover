package com.northgate.simple.quotation.common.repository;

import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.quotation.common.model.QuoteFilter;

import java.time.Instant;
import java.time.ZoneOffset;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/** QuoteFilter → JPA criteria. OPEN and EXPIRED depend on the validity at "now". */
public final class QuoteSpecifications {

    private QuoteSpecifications() {
    }

    public static Specification<Quote> of(QuoteFilter filter, Instant now) {
        return (root, query, cb) -> {
            var where = cb.conjunction();
            if (filter.status() != null) {
                where = cb.and(where, switch (filter.status()) {
                    case "OPEN" -> cb.and(cb.equal(root.get("status"), "OPEN"),
                            cb.greaterThan(root.get("expiresAt"), now));
                    case "EXPIRED" -> cb.and(cb.equal(root.get("status"), "OPEN"),
                            cb.lessThanOrEqualTo(root.get("expiresAt"), now));
                    default -> cb.equal(root.get("status"), filter.status());
                });
            }
            if (filter.readyToIssue()) {
                // Same rule as issuing: open, valid, reviewed (or not needed) and not starting in the past.
                where = cb.and(where, cb.equal(root.get("status"), "OPEN"),
                        cb.lessThanOrEqualTo(root.get("createdAt"), now), cb.greaterThan(root.get("expiresAt"), now),
                        root.get("reviewStatus").in("NOT_REQUIRED", "APPROVED"),
                        cb.greaterThanOrEqualTo(root.get("startDate"), now.atZone(ZoneOffset.UTC).toLocalDate()));
            }
            if (filter.businessIdNumber() != null) {
                where = cb.and(where, cb.equal(root.get("businessIdNumber"), filter.businessIdNumber()));
            }
            if (filter.reviewStatuses() != null && !filter.reviewStatuses().isEmpty()) {
                where = cb.and(where, root.get("reviewStatus").in(filter.reviewStatuses()));
            }
            if (filter.businessType() != null) {
                where = cb.and(where, cb.equal(root.get("businessType"), filter.businessType()));
            }
            if (filter.businessName() != null) {
                where = cb.and(where, cb.like(cb.lower(root.get("businessName")),
                        filter.businessName().toLowerCase().replace("%", "\\%") + "%"));
            }
            return where;
        };
    }

    /** The review history lists the latest decisions first; everything else the newest quotes. */
    public static Sort sort(QuoteFilter filter) {
        return filter.reviewHistory()
                ? Sort.by(Sort.Order.desc("reviewedAt"), Sort.Order.desc("id"))
                : Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }
}
