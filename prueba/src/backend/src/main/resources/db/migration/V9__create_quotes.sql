CREATE TABLE write_model.quotes (
    id UUID PRIMARY KEY,

    business_name VARCHAR(255) NOT NULL,
    business_type VARCHAR(30) NOT NULL,

    insured_value NUMERIC(19, 2) NOT NULL,
    annual_premium NUMERIC(19, 2) NOT NULL,
    currency CHAR(3) NOT NULL,

    start_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expired_at TIMESTAMPTZ NOT NULL,

    status VARCHAR(20) NOT NULL,
    review_status VARCHAR(20) NOT NULL,

    market_id VARCHAR(100) NOT NULL,
    market_version INTEGER NOT NULL,

    policy_id UUID,

    version BIGINT NOT NULL,
    persistence_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT fk_quotes_market_configuration
        FOREIGN KEY (market_id, market_version)
        REFERENCES write_model.market_configurations (
            market_id,
            version
        )
        ON DELETE RESTRICT,

    CONSTRAINT uq_quotes_policy_id
        UNIQUE (policy_id),

    CONSTRAINT chk_quotes_business_name
        CHECK (BTRIM(business_name) <> ''),

    CONSTRAINT chk_quotes_business_type
        CHECK (
            business_type IN (
                'OFFICE',
                'RETAIL_SHOP',
                'RESTAURANT',
                'WORKSHOP'
            )
        ),

    CONSTRAINT chk_quotes_insured_value
        CHECK (insured_value > 0),

    CONSTRAINT chk_quotes_annual_premium
        CHECK (annual_premium > 0),

    CONSTRAINT chk_quotes_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT chk_quotes_validity
        CHECK (
            expired_at > created_at
            AND expired_at <= created_at + INTERVAL '720 hours'
        ),

    CONSTRAINT chk_quotes_status
        CHECK (
            status IN ('OPEN', 'ISSUED')
        ),

    CONSTRAINT chk_quotes_review_status
        CHECK (
            review_status IN (
                'NOT_REQUIRED',
                'PENDING',
                'APPROVED',
                'REJECTED'
            )
        ),

    CONSTRAINT chk_quotes_policy_relationship
        CHECK (
            (status = 'OPEN' AND policy_id IS NULL)
            OR
            (status = 'ISSUED' AND policy_id IS NOT NULL)
        ),

    CONSTRAINT chk_quotes_issuance_review
        CHECK (
            status <> 'ISSUED'
            OR review_status IN ('NOT_REQUIRED', 'APPROVED')
        ),

    CONSTRAINT chk_quotes_market_version
        CHECK (market_version > 0),

    CONSTRAINT chk_quotes_version
        CHECK (version >= 1),

    CONSTRAINT chk_quotes_persistence_version
        CHECK (persistence_version >= 0)
);

CREATE INDEX idx_quotes_market_configuration
    ON write_model.quotes (market_id, market_version);


CREATE FUNCTION write_model.protect_quote_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF ROW(
        NEW.id,
        NEW.business_name,
        NEW.business_type,
        NEW.insured_value,
        NEW.annual_premium,
        NEW.currency,
        NEW.start_date,
        NEW.created_at,
        NEW.expired_at,
        NEW.market_id,
        NEW.market_version
    ) IS DISTINCT FROM ROW(
        OLD.id,
        OLD.business_name,
        OLD.business_type,
        OLD.insured_value,
        OLD.annual_premium,
        OLD.currency,
        OLD.start_date,
        OLD.created_at,
        OLD.expired_at,
        OLD.market_id,
        OLD.market_version
    ) THEN

        RAISE EXCEPTION
            'Immutable quote attributes cannot be modified: %',
            OLD.id
            USING ERRCODE = '23514';

    END IF;

    IF OLD.status = 'ISSUED' THEN

        RAISE EXCEPTION
            'Issued quotes cannot be modified: %',
            OLD.id
            USING ERRCODE = '23514';

    END IF;

    IF NEW.version <= OLD.version THEN

        RAISE EXCEPTION
            'Quote version must increase: %',
            OLD.id
            USING ERRCODE = '23514';

    END IF;

    IF NEW.persistence_version <> OLD.persistence_version + 1 THEN

        RAISE EXCEPTION
            'Invalid quote persistence version: %',
            OLD.id
            USING ERRCODE = '23514';

    END IF;

    RETURN NEW;

END;
$$;


CREATE TRIGGER trg_protect_quote_update
    BEFORE UPDATE
    ON write_model.quotes
    FOR EACH ROW
    EXECUTE FUNCTION write_model.protect_quote_update();


CREATE FUNCTION write_model.prevent_quote_deletion()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    RAISE EXCEPTION
        'Quotes cannot be physically deleted'
        USING ERRCODE = '23514';

END;
$$;


CREATE TRIGGER trg_prevent_quote_delete
    BEFORE DELETE
    ON write_model.quotes
    FOR EACH ROW
    EXECUTE FUNCTION write_model.prevent_quote_deletion();


CREATE TRIGGER trg_prevent_quote_truncate
    BEFORE TRUNCATE
    ON write_model.quotes
    FOR EACH STATEMENT
    EXECUTE FUNCTION write_model.prevent_quote_deletion();