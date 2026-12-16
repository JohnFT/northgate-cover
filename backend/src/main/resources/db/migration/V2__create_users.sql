CREATE TABLE write_model.users (
    id UUID NOT NULL,
    username VARCHAR(100) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    id_number VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL,
    persistence_version BIGINT NOT NULL,

    CONSTRAINT pk_users
        PRIMARY KEY (id),

    CONSTRAINT uk_users_username
        UNIQUE (username),

    CONSTRAINT uk_users_id_number
        UNIQUE (id_number),

    CONSTRAINT ck_users_status
        CHECK (status IN ('ACTIVE', 'INACTIVE')),

    CONSTRAINT ck_users_version
        CHECK (version >= 1),

    CONSTRAINT ck_users_persistence_version
        CHECK (persistence_version >= 0),

    CONSTRAINT ck_users_username
        CHECK (LENGTH(TRIM(username)) > 0),

    CONSTRAINT ck_users_first_name
        CHECK (LENGTH(TRIM(first_name)) > 0),

    CONSTRAINT ck_users_last_name
        CHECK (LENGTH(TRIM(last_name)) > 0),

    CONSTRAINT ck_users_id_number
        CHECK (LENGTH(TRIM(id_number)) > 0)
);