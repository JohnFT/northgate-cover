-- Technical user that signs records imported from the simple backend
-- (its users live in its own schema and do not exist here). No credentials,
-- inactive: it can never log in.
INSERT INTO write_model.users (id, username, first_name, last_name, id_number, status, created_at, version,
                               persistence_version)
VALUES ('00000000-0000-0000-0000-00000000517e', 'simple-backend-sync', 'Simple', 'Backend', 'SIMPLE-SYNC',
        'INACTIVE', now(), 1, 0)
ON CONFLICT (id) DO NOTHING;
