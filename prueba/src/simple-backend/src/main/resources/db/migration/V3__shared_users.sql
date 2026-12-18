-- Users are shared with the main backend (write_model.users, user_credentials, user_roles),
-- so actor ids are the same in both systems. The own table goes away.
DROP TABLE users;
