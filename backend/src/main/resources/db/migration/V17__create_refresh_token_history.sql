CREATE TABLE write_model.refresh_token_history (

    token_hash VARCHAR(64) NOT NULL,

    session_id UUID NOT NULL,

    consumed_at TIMESTAMPTZ NOT NULL,

    original_expires_at TIMESTAMPTZ NOT NULL,

    aggregate_version BIGINT NOT NULL,

    CONSTRAINT pk_refresh_token_history
        PRIMARY KEY (token_hash),

    CONSTRAINT fk_refresh_token_history_session
        FOREIGN KEY (session_id)
        REFERENCES write_model.authentication_sessions (id),

    CONSTRAINT uq_refresh_token_history_session_version
        UNIQUE (session_id, aggregate_version),

    CONSTRAINT ck_refresh_token_history_hash
        CHECK (
            token_hash ~ '^[a-f0-9]{64}$'
        ),

    CONSTRAINT ck_refresh_token_history_consumption
        CHECK (
            consumed_at < original_expires_at
        ),

    CONSTRAINT ck_refresh_token_history_version
        CHECK (
            aggregate_version >= 2
        )
);

CREATE INDEX idx_refresh_token_history_session
    ON write_model.refresh_token_history (session_id);