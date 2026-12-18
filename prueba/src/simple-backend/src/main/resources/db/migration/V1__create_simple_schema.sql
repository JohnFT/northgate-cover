-- Simple backend schema. Plain tables, statuses stored, no event sourcing.
-- "origin" marks where a row was created (SIMPLE or CURRENT), for the two-way sync.

CREATE SEQUENCE policy_number_seq;

CREATE TABLE users (
    id                   UUID PRIMARY KEY,
    username             VARCHAR(100) NOT NULL UNIQUE,
    email                VARCHAR(255) UNIQUE,
    first_name           VARCHAR(100) NOT NULL,
    last_name            VARCHAR(100) NOT NULL,
    password_hash        VARCHAR(100) NOT NULL,
    roles                VARCHAR(200) NOT NULL,
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMPTZ  NOT NULL
);

CREATE TABLE quotes (
    id                 UUID PRIMARY KEY,
    business_name      VARCHAR(255)   NOT NULL,
    business_id_type   VARCHAR(10),
    business_id_number VARCHAR(20),
    business_type      VARCHAR(20)    NOT NULL,
    insured_value      NUMERIC(17, 2) NOT NULL,
    annual_premium     NUMERIC(17, 2) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    market_id          VARCHAR(50)    NOT NULL,
    market_version     INTEGER        NOT NULL,
    start_date         DATE           NOT NULL,
    status             VARCHAR(10)    NOT NULL CHECK (status IN ('OPEN', 'ISSUED')),
    review_status      VARCHAR(20)    NOT NULL CHECK (review_status IN ('NOT_REQUIRED', 'PENDING', 'APPROVED', 'REJECTED')),
    reviewed_at        TIMESTAMPTZ,
    reviewed_by        UUID,
    review_reason      TEXT,
    reason             TEXT,
    created_at         TIMESTAMPTZ    NOT NULL,
    created_by         UUID,
    expires_at         TIMESTAMPTZ    NOT NULL,
    policy_id          UUID,
    origin             VARCHAR(10)    NOT NULL DEFAULT 'SIMPLE'
);
CREATE INDEX ix_quotes_created_at ON quotes (created_at DESC);

CREATE TABLE policies (
    id             UUID PRIMARY KEY,
    policy_number  VARCHAR(30)  NOT NULL UNIQUE,
    quote_id       UUID         NOT NULL UNIQUE,
    business_name  VARCHAR(255) NOT NULL,
    business_type  VARCHAR(20)  NOT NULL,
    currency       CHAR(3)      NOT NULL,
    market_id      VARCHAR(50)  NOT NULL,
    market_version INTEGER      NOT NULL,
    start_date     DATE         NOT NULL,
    end_date       DATE         NOT NULL,
    issued_at      TIMESTAMPTZ  NOT NULL,
    issued_by      UUID,
    issue_reason   TEXT,
    origin         VARCHAR(10)  NOT NULL DEFAULT 'SIMPLE'
);

CREATE TABLE policy_versions (
    policy_id      UUID           NOT NULL REFERENCES policies (id),
    version_number INTEGER        NOT NULL,
    insured_value  NUMERIC(17, 2) NOT NULL,
    annual_premium NUMERIC(17, 2) NOT NULL,
    effective_date DATE           NOT NULL,
    reason         TEXT,
    created_at     TIMESTAMPTZ    NOT NULL,
    created_by     UUID,
    PRIMARY KEY (policy_id, version_number)
);

CREATE TABLE cancellations (
    id                UUID PRIMARY KEY,
    policy_id         UUID        NOT NULL REFERENCES policies (id),
    effective_date    DATE        NOT NULL,
    reason            TEXT,
    requested_at      TIMESTAMPTZ NOT NULL,
    requested_by      UUID,
    withdrawn_at      TIMESTAMPTZ,
    withdrawn_by      UUID,
    withdrawal_reason TEXT
);

-- Premium ledger: rows are only inserted (corrections are compensating movements).
CREATE TABLE premium_movements (
    id                    UUID PRIMARY KEY,
    policy_id             UUID           NOT NULL REFERENCES policies (id),
    type                  VARCHAR(30)    NOT NULL,
    amount                NUMERIC(17, 2) NOT NULL,
    currency              CHAR(3)        NOT NULL,
    effective_date        DATE           NOT NULL,
    policy_version_number INTEGER,
    cancellation_id       UUID,
    related_movement_id   UUID,
    reason                TEXT,
    created_at            TIMESTAMPTZ    NOT NULL,
    created_by            UUID
);
CREATE INDEX ix_premium_movements_policy ON premium_movements (policy_id, created_at);
