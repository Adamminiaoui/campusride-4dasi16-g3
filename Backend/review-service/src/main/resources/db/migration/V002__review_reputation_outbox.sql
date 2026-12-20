-- Additive C2 migration. Apply before enabling the c2 profile.
CREATE TABLE IF NOT EXISTS review_reputation_versions (
    user_id BIGINT NOT NULL PRIMARY KEY,
    reputation_version BIGINT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS review_reputation_outbox (
    event_id CHAR(36) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    reputation_version BIGINT NOT NULL,
    payload TEXT NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_ms BIGINT NOT NULL,
    published_ms BIGINT NULL,
    CONSTRAINT uk_reputation_version UNIQUE (user_id, reputation_version),
    INDEX ix_reputation_dispatch (published_ms, next_attempt_ms)
) ENGINE=InnoDB;
