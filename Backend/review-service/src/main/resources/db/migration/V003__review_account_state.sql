-- MariaDB 11.4. Requires V001. Preserve existing invitations and their history.
ALTER TABLE review_invitations
    DROP CONSTRAINT IF EXISTS ck_invitation_status,
    ADD CONSTRAINT ck_invitation_status CHECK (status IN ('PENDING','COMPLETED','EXPIRED','CANCELLED'));

CREATE TABLE IF NOT EXISTS review_account_state (
    user_id BIGINT NOT NULL PRIMARY KEY,
    account_version BIGINT NOT NULL,
    status VARCHAR(12) NOT NULL CHECK (status IN ('UNKNOWN','ACTIVE','DISABLED'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS review_account_receipts (
    event_id CHAR(36) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    account_version BIGINT NOT NULL,
    status VARCHAR(12) NOT NULL,
    occurred_at VARCHAR(40) NOT NULL,
    INDEX ix_account_event (user_id, account_version)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS review_profile_outbox (
    event_id CHAR(36) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    account_version BIGINT NOT NULL,
    payload TEXT NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_ms BIGINT NOT NULL,
    published_ms BIGINT NULL,
    CONSTRAINT uk_profile_version UNIQUE (user_id, account_version),
    INDEX ix_profile_dispatch (published_ms, next_attempt_ms)
) ENGINE=InnoDB;
