CREATE FUNCTION write_model.validate_session_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF NEW.id IS DISTINCT FROM OLD.id
        OR NEW.user_id IS DISTINCT FROM OLD.user_id
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
        OR NEW.expires_at IS DISTINCT FROM OLD.expires_at
    THEN
        RAISE EXCEPTION
            'Immutable session attributes cannot be modified';
    END IF;

    IF OLD.revoked_at IS NOT NULL THEN
        RAISE EXCEPTION
            'Revoked sessions cannot be modified';
    END IF;

    IF NEW.version <> OLD.version + 1 THEN
        RAISE EXCEPTION
            'Invalid session aggregate version';
    END IF;

    IF NEW.persistence_version <> OLD.persistence_version + 1 THEN
        RAISE EXCEPTION
            'Invalid session persistence version';
    END IF;

    IF NEW.revoked_at IS NOT NULL THEN

        IF NEW.refresh_token_hash
                IS DISTINCT FROM OLD.refresh_token_hash
            OR NEW.refresh_token_expires_at
                IS DISTINCT FROM OLD.refresh_token_expires_at
            OR NEW.last_refreshed_at
                IS DISTINCT FROM OLD.last_refreshed_at
        THEN
            RAISE EXCEPTION
                'Revocation cannot modify refresh token information';
        END IF;

    ELSE

        IF NEW.refresh_token_hash = OLD.refresh_token_hash
            OR NEW.last_refreshed_at IS NULL
            OR NEW.last_refreshed_at < COALESCE(
                OLD.last_refreshed_at,
                OLD.created_at
            )
            OR NEW.last_refreshed_at >= OLD.refresh_token_expires_at
        THEN
            RAISE EXCEPTION
                'Invalid refresh token rotation';
        END IF;

    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_validate_session_update
BEFORE UPDATE
ON write_model.authentication_sessions
FOR EACH ROW
EXECUTE FUNCTION write_model.validate_session_update();

CREATE FUNCTION write_model.prevent_refresh_history_modification()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    RAISE EXCEPTION
        'Refresh token history is immutable';

END;
$$;

CREATE TRIGGER trg_prevent_refresh_history_modification
BEFORE UPDATE OR DELETE
ON write_model.refresh_token_history
FOR EACH ROW
EXECUTE FUNCTION
    write_model.prevent_refresh_history_modification();

CREATE TRIGGER trg_prevent_refresh_history_truncate
BEFORE TRUNCATE
ON write_model.refresh_token_history
FOR EACH STATEMENT
EXECUTE FUNCTION
    write_model.prevent_refresh_history_modification();