-- Tests only: the main backend's user tables, which the simple backend shares at runtime.
CREATE SCHEMA IF NOT EXISTS write_model;

CREATE TABLE write_model.users (
    id                  UUID PRIMARY KEY,
    username            VARCHAR(100) NOT NULL UNIQUE,
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100) NOT NULL,
    id_number           VARCHAR(50)  NOT NULL,
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at          TIMESTAMPTZ  NOT NULL,
    version             BIGINT       NOT NULL,
    persistence_version BIGINT       NOT NULL,
    email               VARCHAR(254) UNIQUE,
    id_type             VARCHAR(20)
);

CREATE TABLE write_model.user_credentials (
    user_id                       UUID PRIMARY KEY REFERENCES write_model.users (id),
    password_hash                 VARCHAR(512) NOT NULL,
    failed_attempts               INTEGER      NOT NULL,
    locked_until                  TIMESTAMPTZ,
    password_changed_at           TIMESTAMPTZ  NOT NULL,
    created_at                    TIMESTAMPTZ  NOT NULL,
    version                       BIGINT       NOT NULL,
    persistence_version           BIGINT       NOT NULL,
    temporary_password_hash       VARCHAR(512),
    temporary_password_expires_at TIMESTAMPTZ,
    password_change_required      BOOLEAN      NOT NULL DEFAULT FALSE
);

CREATE TABLE write_model.user_roles (
    user_id UUID        NOT NULL REFERENCES write_model.user_credentials (user_id),
    role    VARCHAR(50) NOT NULL CHECK (role IN ('ADMIN', 'AGENT', 'RISK_ANALYST')),
    PRIMARY KEY (user_id, role)
);
