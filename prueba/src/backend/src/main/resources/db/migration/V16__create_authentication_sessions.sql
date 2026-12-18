CREATE TABLE write_model.authentication_sessions (

    id UUID NOT NULL,

    user_id UUID NOT NULL,

    refresh_token_hash VARCHAR(64) NOT NULL,

    created_at TIMESTAMPTZ NOT NULL,

    expires_at TIMESTAMPTZ NOT NULL,

    refresh_token_expires_at TIMESTAMPTZ NOT NULL,

    last_refreshed_at TIMESTAMPTZ,

    revoked_at TIMESTAMPTZ,

    revoked_by UUID,

    revocation_reason VARCHAR(100),

    version BIGINT NOT NULL,

    persistence_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT pk_authentication_sessions
        PRIMARY KEY (id),

    CONSTRAINT fk_authentication_sessions_user
        FOREIGN KEY (user_id)
        REFERENCES write_model.users (id),

    CONSTRAINT fk_authentication_sessions_revoked_by
        FOREIGN KEY (revoked_by)
        REFERENCES write_model.users (id),

    CONSTRAINT uq_authentication_sessions_token_hash
        UNIQUE (refresh_token_hash),

    CONSTRAINT ck_authentication_sessions_token_hash
        CHECK (
            refresh_token_hash ~ '^[a-f0-9]{64}$'
        ),

    CONSTRAINT ck_authentication_sessions_expiration
        CHECK (
            expires_at > created_at
            AND refresh_token_expires_at > created_at
            AND refresh_token_expires_at <= expires_at
        ),

    CONSTRAINT ck_authentication_sessions_last_refresh
        CHECK (
            last_refreshed_at IS NULL
            OR (
                last_refreshed_at >= created_at
                AND last_refreshed_at < refresh_token_expires_at
            )
        ),

    CONSTRAINT ck_authentication_sessions_revocation
        CHECK (
            (
                revoked_at IS NULL
                AND revoked_by IS NULL
                AND revocation_reason IS NULL
            )
            OR
            (
                revoked_at IS NOT NULL
                AND revoked_at >= COALESCE(
                    last_refreshed_at,
                    created_at
                )
                AND revoked_at < refresh_token_expires_at
                AND revocation_reason IS NOT NULL
                AND LENGTH(TRIM(revocation_reason)) > 0
            )
        ),

    CONSTRAINT ck_authentication_sessions_version
        CHECK (version >= 1),

    CONSTRAINT ck_authentication_sessions_persistence_version
        CHECK (persistence_version >= 0)
);

CREATE INDEX idx_authentication_sessions_user_id
    ON write_model.authentication_sessions (user_id);

CREATE INDEX idx_authentication_sessions_active_user
    ON write_model.authentication_sessions (
        user_id,
        refresh_token_expires_at
    )
    WHERE revoked_at IS NULL;

CREATE INDEX idx_authentication_sessions_expiration
    ON write_model.authentication_sessions (expires_at);