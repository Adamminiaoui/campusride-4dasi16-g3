-- C1. Apply manually to review_db before activating the c1 profile.
-- All *_ms timestamps are UTC epoch milliseconds.
CREATE TABLE IF NOT EXISTS review_booking_receipts (
    event_id CHAR(36) NOT NULL PRIMARY KEY,
    booking_id BIGINT NOT NULL UNIQUE,
    ride_id BIGINT NOT NULL,
    driver_id BIGINT NOT NULL,
    passenger_id BIGINT NOT NULL,
    completed_ms BIGINT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS review_invitations (
    id CHAR(36) NOT NULL PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    ride_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    target_user_id BIGINT NOT NULL,
    status VARCHAR(12) NOT NULL,
    created_ms BIGINT NOT NULL,
    expires_ms BIGINT NOT NULL,
    CONSTRAINT fk_invitation_booking FOREIGN KEY (booking_id) REFERENCES review_booking_receipts(booking_id),
    CONSTRAINT uk_invitation_direction UNIQUE (ride_id, author_id, target_user_id),
    CONSTRAINT uk_booking_direction UNIQUE (booking_id, author_id),
    CONSTRAINT ck_invitation_status CHECK (status IN ('PENDING','COMPLETED','EXPIRED')),
    CONSTRAINT ck_invitation_people CHECK (author_id <> target_user_id),
    INDEX ix_invitation_expiry (status, expires_ms)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS review_invitation_outbox (
    event_id CHAR(36) NOT NULL PRIMARY KEY,
    invitation_id CHAR(36) NOT NULL UNIQUE,
    payload TEXT NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_ms BIGINT NOT NULL,
    published_ms BIGINT NULL,
    CONSTRAINT fk_outbox_invitation FOREIGN KEY (invitation_id) REFERENCES review_invitations(id),
    INDEX ix_invitation_dispatch (published_ms, next_attempt_ms)
) ENGINE=InnoDB;
