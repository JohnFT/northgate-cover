-- Administrators create users through POST /api/users, an idempotent command.
ALTER TABLE write_model.idempotency_records
    DROP CONSTRAINT ck_idempotency_records_operation;

ALTER TABLE write_model.idempotency_records
    ADD CONSTRAINT ck_idempotency_records_operation
        CHECK (
            operation IN (
                'CREATE_QUOTE',
                'APPROVE_QUOTE',
                'REJECT_QUOTE',
                'ISSUE_POLICY',
                'ENDORSE_POLICY',
                'CANCEL_POLICY',
                'WITHDRAW_CANCELLATION',
                'CREATE_USER'
            )
        );
