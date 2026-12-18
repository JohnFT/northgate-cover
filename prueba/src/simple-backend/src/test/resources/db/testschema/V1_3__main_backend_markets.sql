-- Tests only: the main backend's market tables (copies of its V8 and V31), which the simple backend shares at runtime.
CREATE TABLE write_model.market_configurations (
    market_id VARCHAR(100) NOT NULL,
    version INTEGER NOT NULL,
    configuration JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_market_configurations
        PRIMARY KEY (market_id, version),

    CONSTRAINT chk_market_configuration_version
        CHECK (version > 0),

    CONSTRAINT chk_market_configuration_id
        CHECK (LENGTH(TRIM(market_id)) > 0),

    CONSTRAINT chk_market_configuration_json
        CHECK (jsonb_typeof(configuration) = 'object')
);

CREATE FUNCTION write_model.prevent_market_configuration_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION
        'Market configurations are immutable. Register a new version instead.'
        USING ERRCODE = '23514';

    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_market_configuration_immutable
BEFORE UPDATE OR DELETE
ON write_model.market_configurations
FOR EACH ROW
EXECUTE FUNCTION
    write_model.prevent_market_configuration_mutation();


CREATE TRIGGER trg_market_configuration_prevent_truncate
BEFORE TRUNCATE
ON write_model.market_configurations
FOR EACH STATEMENT
EXECUTE FUNCTION
    write_model.prevent_market_configuration_mutation();


ALTER TABLE write_model.market_configurations
ADD CONSTRAINT chk_market_configuration_identity
CHECK (
    (configuration -> 'id' ->> 'marketId')
        IS NOT DISTINCT FROM market_id
    AND
    (configuration -> 'id' -> 'version')
        IS NOT DISTINCT FROM to_jsonb(version)
);
-- Market configurations move from application.yml to the database.
--
-- write_model.market_configurations keeps the immutable versions (V8). This
-- migration adds who created each version and the periods in which a version is
-- in force (market_activations). Both backends (main and simple) use these tables.
-- A version is in force at instant t when valid_from <= t < valid_to (valid_to
-- NULL = open-ended). At most one version per currency is in force at a time.

ALTER TABLE write_model.market_configurations
    ADD COLUMN created_by UUID REFERENCES write_model.users (id);

-- The initial versions, exactly as the application registered them from its YAML.
INSERT INTO write_model.market_configurations (market_id, version, configuration, created_at)
VALUES
    ('EXERCISE_EUR', 1, '{"id": {"marketId": "EXERCISE_EUR", "version": 1}, "version": 1, "currency": "EUR",
      "minimumInsuredValue": 10000, "maximumInsuredValue": 2000000, "minimumPremium": 150,
      "riskLoadingThreshold": 500000, "riskLoadingFactor": 1.10, "manualReviewThreshold": 500000,
      "rates": {"OFFICE": 1.20, "RETAIL_SHOP": 2.10, "RESTAURANT": 3.40, "WORKSHOP": 4.50}}', now()),
    ('EXERCISE_USD', 1, '{"id": {"marketId": "EXERCISE_USD", "version": 1}, "version": 1, "currency": "USD",
      "minimumInsuredValue": 11000, "maximumInsuredValue": 2150000, "minimumPremium": 160,
      "riskLoadingThreshold": 535000, "riskLoadingFactor": 1.10, "manualReviewThreshold": 535000,
      "rates": {"OFFICE": 1.20, "RETAIL_SHOP": 2.10, "RESTAURANT": 3.40, "WORKSHOP": 4.50}}', now()),
    ('EXERCISE_COP', 1, '{"id": {"marketId": "EXERCISE_COP", "version": 1}, "version": 1, "currency": "COP",
      "minimumInsuredValue": 38000000, "maximumInsuredValue": 7500000000, "minimumPremium": 560000,
      "riskLoadingThreshold": 1880000000, "riskLoadingFactor": 1.10, "manualReviewThreshold": 1880000000,
      "rates": {"OFFICE": 1.20, "RETAIL_SHOP": 2.10, "RESTAURANT": 3.40, "WORKSHOP": 4.50}}', now())
ON CONFLICT (market_id, version) DO NOTHING;

CREATE TABLE write_model.market_activations (
    id         UUID        NOT NULL,
    market_id  VARCHAR(100) NOT NULL,
    version    INTEGER     NOT NULL,
    currency   CHAR(3)     NOT NULL,
    valid_from TIMESTAMPTZ NOT NULL,
    valid_to   TIMESTAMPTZ,
    created_by UUID REFERENCES write_model.users (id),
    created_at TIMESTAMPTZ NOT NULL,
    ended_by   UUID REFERENCES write_model.users (id),
    ended_at   TIMESTAMPTZ,

    CONSTRAINT pk_market_activations PRIMARY KEY (id),
    CONSTRAINT fk_market_activation_configuration
        FOREIGN KEY (market_id, version) REFERENCES write_model.market_configurations (market_id, version),
    CONSTRAINT chk_market_activation_period CHECK (valid_to IS NULL OR valid_to > valid_from)
);

CREATE INDEX idx_market_activations_currency ON write_model.market_activations (currency, valid_from);

-- Rules both backends get for free:
-- * the currency is the configuration's and periods of one currency never overlap
--   (serialized per currency with an advisory lock, error 23P01);
-- * the past is never rewritten: a period can only be shortened, from now on, until it
--   has ended (5 minutes of clock tolerance); only a period that has not started yet can be
--   deleted (error 23514).
CREATE FUNCTION write_model.guard_market_activation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.valid_from <= now() THEN
            RAISE EXCEPTION 'A market activation that has started cannot be deleted' USING ERRCODE = '23514';
        END IF;
        RETURN OLD;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF NEW.id <> OLD.id OR NEW.market_id <> OLD.market_id OR NEW.version <> OLD.version
                OR NEW.currency <> OLD.currency OR NEW.valid_from <> OLD.valid_from
                OR NEW.created_by IS DISTINCT FROM OLD.created_by OR NEW.created_at <> OLD.created_at THEN
            RAISE EXCEPTION 'Only the end of a market activation can change' USING ERRCODE = '23514';
        END IF;
        IF OLD.valid_to IS NOT NULL AND OLD.valid_to <= now() THEN
            RAISE EXCEPTION 'An ended market activation cannot change' USING ERRCODE = '23514';
        END IF;
        -- "now" comes from the application servers: allow them a small clock difference.
        IF NEW.valid_to IS NULL OR NEW.valid_to < now() - INTERVAL '5 minutes'
                OR (OLD.valid_to IS NOT NULL AND NEW.valid_to > OLD.valid_to) THEN
            RAISE EXCEPTION 'A market activation can only be shortened, from now on' USING ERRCODE = '23514';
        END IF;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM write_model.market_configurations c
                   WHERE c.market_id = NEW.market_id AND c.version = NEW.version
                     AND c.configuration ->> 'currency' = NEW.currency) THEN
        RAISE EXCEPTION 'Market activation currency differs from its configuration' USING ERRCODE = '23514';
    END IF;

    PERFORM pg_advisory_xact_lock(hashtext('market_activation:' || NEW.currency));
    IF EXISTS (SELECT 1 FROM write_model.market_activations a
               WHERE a.currency = NEW.currency AND a.id <> NEW.id
                 AND tstzrange(a.valid_from, a.valid_to) && tstzrange(NEW.valid_from, NEW.valid_to)) THEN
        RAISE EXCEPTION 'Market activations of % overlap', NEW.currency USING ERRCODE = '23P01';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_market_activation_guard
BEFORE INSERT OR UPDATE OR DELETE ON write_model.market_activations
FOR EACH ROW EXECUTE FUNCTION write_model.guard_market_activation();

-- The initial versions are in force from the start, with no end.
INSERT INTO write_model.market_activations (id, market_id, version, currency, valid_from, created_at)
SELECT gen_random_uuid(), market_id, 1, configuration ->> 'currency', TIMESTAMPTZ '2000-01-01 00:00:00+00', now()
FROM write_model.market_configurations
WHERE version = 1 AND market_id IN ('EXERCISE_EUR', 'EXERCISE_USD', 'EXERCISE_COP');
