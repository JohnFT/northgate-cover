CREATE TABLE write_model.user_credentials (
    user_id UUID NOT NULL,
    password_hash VARCHAR(512) NOT NULL,
    failed_attempts INTEGER NOT NULL,
    locked_until TIMESTAMPTZ,
    password_changed_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL,
    persistence_version BIGINT NOT NULL,

    CONSTRAINT pk_user_credentials
        PRIMARY KEY (user_id),

    CONSTRAINT fk_user_credentials_user
        FOREIGN KEY (user_id)
        REFERENCES write_model.users (id)
        ON DELETE RESTRICT,

    CONSTRAINT ck_credentials_failed_attempts
        CHECK (failed_attempts >= 0),

    CONSTRAINT ck_credentials_password_hash
        CHECK (LENGTH(TRIM(password_hash)) > 0),

    CONSTRAINT ck_credentials_password_changed_at
        CHECK (password_changed_at >= created_at),

    CONSTRAINT ck_credentials_lock
        CHECK (
            locked_until IS NULL
            OR (
                failed_attempts > 0
                AND locked_until > created_at
            )
        ),

    CONSTRAINT ck_credentials_version
        CHECK (version >= 1),

    CONSTRAINT ck_credentials_persistence_version
        CHECK (persistence_version >= 0)
);


CREATE TABLE write_model.user_roles (
    user_id UUID NOT NULL,
    role VARCHAR(50) NOT NULL,

    CONSTRAINT pk_user_roles
        PRIMARY KEY (user_id, role),

    CONSTRAINT fk_user_roles_credentials
        FOREIGN KEY (user_id)
        REFERENCES write_model.user_credentials (user_id)
        ON DELETE RESTRICT,

    CONSTRAINT ck_user_roles_role
        CHECK (
            role IN (
                'ADMIN',
                'AGENT',
                'RISK_ANALYST'
            )
        )
);


CREATE INDEX idx_user_roles_role
    ON write_model.user_roles (role);