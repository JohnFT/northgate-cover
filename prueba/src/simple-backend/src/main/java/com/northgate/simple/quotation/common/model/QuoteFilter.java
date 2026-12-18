package com.northgate.simple.quotation.common.model;

import java.util.List;

/** Optional quote search filters; null or empty means "any". */
public record QuoteFilter(String status, List<String> reviewStatuses, String businessType, String businessName) {

    public boolean reviewHistory() {
        return reviewStatuses != null && !reviewStatuses.isEmpty()
                && List.of("APPROVED", "REJECTED").containsAll(reviewStatuses);
    }
}
