-- Email ownership: set when the user proves control of the address
-- (verified email from an OAuth provider, a one-time code, or a password-reset link).
ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE AFTER email;

-- External identities ("Log in with Google/GitHub/..."). One user can link several providers.
CREATE TABLE user_identities (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    user_id           BIGINT       NOT NULL,
    provider          VARCHAR(32)  NOT NULL,   -- registration id: google | github | demo
    provider_user_id  VARCHAR(255) NOT NULL,   -- the provider's stable subject id (never the email)
    email             VARCHAR(255) NULL,       -- email reported by the provider at link time
    created_at        TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    last_login_at     TIMESTAMP(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_identity_provider_subject (provider, provider_user_id),
    KEY idx_identity_user (user_id),
    CONSTRAINT fk_identity_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
