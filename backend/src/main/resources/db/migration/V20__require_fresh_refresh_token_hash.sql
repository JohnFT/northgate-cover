-- A refresh token hash may become a session's current hash only in the
-- transaction that reserved it.
--
-- V19 guarantees that every current and consumed hash is registered and that a
-- hash is registered at most once. It does not, on its own, stop a hash that
-- is already registered (for example, a consumed hash in refresh_token_history)
-- from being written again as a current hash: the foreign key is satisfied and
-- the sessions unique constraint only covers current hashes.
--
-- The registry row is inserted by the issuing transaction and can never be
-- updated, so its xmin is the identifier of that transaction. Requiring xmin to
-- match the current transaction rejects every hash reserved earlier, whatever
-- table it appears in.
--
-- Limitations: reservations must not be made inside a subtransaction
-- (savepoint), because xmin would then hold the subtransaction identifier and
-- legitimate writes would be rejected. xmin is a 32-bit transaction identifier;
-- after transaction ID wraparound an ancient reservation could in theory match
-- again. The application additionally only ever writes hashes it has just
-- reserved.

CREATE FUNCTION write_model.require_fresh_refresh_token_hash()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    reservation_xmin xid;
BEGIN

    IF TG_OP = 'UPDATE'
        AND NEW.refresh_token_hash = OLD.refresh_token_hash
    THEN
        RETURN NEW;
    END IF;

    SELECT xmin
    INTO reservation_xmin
    FROM write_model.refresh_token_hashes
    WHERE token_hash = NEW.refresh_token_hash;

    IF reservation_xmin IS NULL
        OR reservation_xmin <> pg_current_xact_id()::xid
    THEN
        RAISE EXCEPTION
            'Refresh token hash must be reserved by the issuing transaction';
    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_require_fresh_refresh_token_hash
BEFORE INSERT OR UPDATE OF refresh_token_hash
ON write_model.authentication_sessions
FOR EACH ROW
EXECUTE FUNCTION write_model.require_fresh_refresh_token_hash();
