CREATE SEQUENCE write_model.policy_number_seq
    AS BIGINT
    START WITH 1
    INCREMENT BY 1
    MINVALUE 1
    NO MAXVALUE
    CACHE 1
    NO CYCLE;


CREATE TABLE write_model.policies (

    id UUID NOT NULL,

    policy_number VARCHAR(40) NOT NULL,

    quote_id UUID NOT NULL,

    business_name VARCHAR(255) NOT NULL,

    business_type VARCHAR(30) NOT NULL,

    start_date DATE NOT NULL,

    end_date DATE NOT NULL,

    market_id VARCHAR(100) NOT NULL,

    market_version INTEGER NOT NULL,

    issued_at TIMESTAMPTZ NOT NULL,

    issued_by UUID NOT NULL,

    version BIGINT NOT NULL,

    persistence_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT pk_policies
        PRIMARY KEY (id),

    CONSTRAINT uq_policies_policy_number
        UNIQUE (policy_number),

    CONSTRAINT uq_policies_quote_id
        UNIQUE (quote_id),

    CONSTRAINT fk_policies_quote
        FOREIGN KEY (quote_id)
        REFERENCES write_model.quotes (id),

    CONSTRAINT fk_policies_market_configuration
        FOREIGN KEY (market_id, market_version)
        REFERENCES write_model.market_configurations (
            market_id,
            version
        ),

    CONSTRAINT fk_policies_issued_by
        FOREIGN KEY (issued_by)
        REFERENCES write_model.users (id),

    CONSTRAINT chk_policies_policy_number
        CHECK (
            policy_number ~
                '^POL-[1-9][0-9]{3}-[0-9]{6,}$'
            AND split_part(policy_number, '-', 3) ~ '[1-9]'
        ),

    CONSTRAINT chk_policies_business_name
        CHECK (length(btrim(business_name)) > 0),

    CONSTRAINT chk_policies_business_type
        CHECK (
            business_type IN (
                'OFFICE',
                'RETAIL_SHOP',
                'RESTAURANT',
                'WORKSHOP'
            )
        ),

    CONSTRAINT chk_policies_term
        CHECK (
            end_date = (
                start_date
                + INTERVAL '1 year'
                - INTERVAL '1 day'
            )::DATE
        ),

    CONSTRAINT chk_policies_market_version
        CHECK (market_version >= 1),

    CONSTRAINT chk_policies_version
        CHECK (version >= 1),

    CONSTRAINT chk_policies_persistence_version
        CHECK (persistence_version >= 0)
);

CREATE INDEX idx_policies_market_configuration
    ON write_model.policies (
        market_id,
        market_version
    );

CREATE INDEX idx_policies_issued_by
    ON write_model.policies (issued_by);