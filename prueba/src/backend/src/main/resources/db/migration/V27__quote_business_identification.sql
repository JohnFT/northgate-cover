ALTER TABLE write_model.quotes
    ADD COLUMN business_id_type VARCHAR(10) CHECK (business_id_type IN ('NIT', 'VAT', 'EIN', 'OTHER')),
    ADD COLUMN business_id_number VARCHAR(20);

ALTER TABLE read_model.quote_summary
    ADD COLUMN business_id_type VARCHAR(10) CHECK (business_id_type IN ('NIT', 'VAT', 'EIN', 'OTHER')),
    ADD COLUMN business_id_number VARCHAR(20);

CREATE FUNCTION write_model.protect_quote_identification()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Immutable quote identification cannot be modified: %', OLD.id
        USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_protect_quote_identification
    BEFORE UPDATE OF business_id_type, business_id_number ON write_model.quotes
    FOR EACH ROW
    WHEN (NEW.business_id_type IS DISTINCT FROM OLD.business_id_type
       OR NEW.business_id_number IS DISTINCT FROM OLD.business_id_number)
    EXECUTE FUNCTION write_model.protect_quote_identification();
