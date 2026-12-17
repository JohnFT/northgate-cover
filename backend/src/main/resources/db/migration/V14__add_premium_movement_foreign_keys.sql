ALTER TABLE write_model.premium_movements

    ADD CONSTRAINT fk_premium_movements_policy

        FOREIGN KEY (policy_id)

        REFERENCES write_model.policies (id)

        ON DELETE RESTRICT;

ALTER TABLE write_model.premium_movements

    ADD CONSTRAINT fk_premium_movements_policy_version

        FOREIGN KEY (
            policy_id,
            policy_version_number
        )

        REFERENCES write_model.policy_versions (
            policy_id,
            version_number
        )

        ON DELETE RESTRICT;

ALTER TABLE write_model.premium_movements

    ADD CONSTRAINT fk_premium_movements_cancellation

        FOREIGN KEY (
            cancellation_id,
            policy_id
        )

        REFERENCES write_model.cancellation_requests (
            id,
            policy_id
        )

        ON DELETE RESTRICT;

CREATE INDEX idx_premium_movements_policy_version
    ON write_model.premium_movements (
        policy_id,
        policy_version_number
    )
    WHERE policy_version_number IS NOT NULL;


CREATE INDEX idx_premium_movements_cancellation
    ON write_model.premium_movements (
        cancellation_id,
        policy_id
    )
    WHERE cancellation_id IS NOT NULL;