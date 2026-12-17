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