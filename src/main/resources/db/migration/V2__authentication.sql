-- Authentication: password hash (BCrypt, 60 chars) and role.
-- Users created before auth existed have no password and cannot log in until one is set.
ALTER TABLE users
    ADD COLUMN password_hash VARCHAR(100) NULL AFTER email,
    ADD COLUMN role          VARCHAR(16)  NOT NULL DEFAULT 'USER' AFTER timezone;
