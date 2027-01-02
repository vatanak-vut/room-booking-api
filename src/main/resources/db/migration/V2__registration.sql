-- True while someone who registered waits for an admin (A78)
ALTER TABLE users
    ADD COLUMN pending BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT users_pending_not_active CHECK (NOT (pending AND active));
