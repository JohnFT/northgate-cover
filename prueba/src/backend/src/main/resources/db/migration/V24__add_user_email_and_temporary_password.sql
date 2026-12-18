-- Users can sign in with their username or their email address, and the email
-- address is where a temporary password is delivered when they forget theirs.
-- Existing users have none yet, so the column is nullable. Addresses are
-- stored trimmed and lower-cased, which lets a plain unique constraint make
-- them unique regardless of case.
ALTER TABLE write_model.users
    ADD COLUMN email VARCHAR(254);

ALTER TABLE write_model.users
    ADD CONSTRAINT uk_users_email
        UNIQUE (email);

ALTER TABLE write_model.users
    ADD CONSTRAINT ck_users_email
        CHECK (
            email IS NULL
            OR (
                email = LOWER(TRIM(email))
                AND email LIKE '_%@_%'
            )
        );

-- A forgotten password is replaced by a temporary one issued through the BFF.
-- It is kept apart from the current password, which keeps working, so that a
-- stranger who requests a reset cannot lock the owner out. Signing in with
-- the temporary password makes it the password and requires the user to
-- change it before doing anything else.
ALTER TABLE write_model.user_credentials
    ADD COLUMN temporary_password_hash VARCHAR(512),
    ADD COLUMN temporary_password_expires_at TIMESTAMPTZ,
    ADD COLUMN password_change_required BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE write_model.user_credentials
    ADD CONSTRAINT ck_credentials_temporary_password
        CHECK (
            (
                temporary_password_hash IS NULL
                AND temporary_password_expires_at IS NULL
            )
            OR (
                LENGTH(TRIM(temporary_password_hash)) > 0
                AND temporary_password_expires_at > created_at
            )
        );
