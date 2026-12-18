-- Kind of identification document (DocumentType). Null for users created
-- before it existed and for the bootstrap administrator; required by
-- POST /api/users. The number stays unique across kinds: it is also the
-- initial password.
ALTER TABLE write_model.users
    ADD COLUMN id_type VARCHAR(20);

ALTER TABLE write_model.users
    ADD CONSTRAINT ck_users_id_type
        CHECK (id_type IS NULL OR id_type IN ('CC', 'CE', 'TI', 'PASSPORT'));
