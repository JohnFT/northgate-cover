package com.northgate.insurance.platform.api.models.idempotency;

import java.util.Objects;

/**
 * Business command operations protected by HTTP idempotency.
 *
 * <p>
 * The {@link #code()} is persisted in {@code write_model.idempotency_records}
 * and restricted by a CHECK constraint. Codes must stay stable across
 * deployments: renaming a constant must not change its code, and a new
 * operation requires a migration that extends the constraint.
 */
public enum IdempotencyOperation {

    CREATE_QUOTE("CREATE_QUOTE"),
    APPROVE_QUOTE("APPROVE_QUOTE"),
    REJECT_QUOTE("REJECT_QUOTE"),
    ISSUE_POLICY("ISSUE_POLICY"),
    ENDORSE_POLICY("ENDORSE_POLICY"),
    CANCEL_POLICY("CANCEL_POLICY"),
    WITHDRAW_ENDORSEMENT("WITHDRAW_ENDORSEMENT"),
    WITHDRAW_CANCELLATION("WITHDRAW_CANCELLATION"),
    CREATE_USER("CREATE_USER");

    private final String code;

    IdempotencyOperation(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static IdempotencyOperation fromCode(String code) {

        Objects.requireNonNull(code, "Operation code is required");

        for (var operation : values()) {

            if (operation.code.equals(code)) {
                return operation;
            }
        }

        throw new IllegalArgumentException("Unknown idempotency operation");
    }
}
