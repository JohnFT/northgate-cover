CREATE TABLE write_model.administrator_protection (
    id SMALLINT NOT NULL,

    CONSTRAINT pk_administrator_protection
        PRIMARY KEY (id),

    CONSTRAINT ck_administrator_protection_singleton
        CHECK (id = 1)
);

INSERT INTO write_model.administrator_protection (id)
VALUES (1);