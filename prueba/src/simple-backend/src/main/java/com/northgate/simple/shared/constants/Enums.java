package com.northgate.simple.shared.constants;

/** Holder of the small enums shared by every layer. */
public final class Enums {

    private Enums() {
    }

    public enum BusinessType { OFFICE, RETAIL_SHOP, RESTAURANT, WORKSHOP }

    public enum BusinessIdType { NIT, VAT, EIN, OTHER }

    public enum QuoteStatus { OPEN, ISSUED, EXPIRED }

    public enum ReviewStatus { NOT_REQUIRED, PENDING, APPROVED, REJECTED }

    public enum PolicyStatus { PENDING, ACTIVE, CANCELLATION_SCHEDULED, CANCELLED, EXPIRED }

    public enum MovementType { ISSUE, ENDORSEMENT, CANCELLATION, CANCELLATION_REVERSAL, ENDORSEMENT_REVERSAL, ADJUSTMENT }

    /** Roles of the shared user tables (write_model.user_roles). */
    public enum Role { ADMIN, AGENT, RISK_ANALYST }

    /** Kind of a user's identification number. */
    public enum IdType { CC, CE, TI, PASSPORT }

    /** Where a row was first created: here or in the current backend (two-way sync). */
    public enum Origin { SIMPLE, CURRENT }
}
