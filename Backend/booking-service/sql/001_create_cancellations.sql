-- One cancellation record per booking. A null cancelled_by means an automated cancellation.
CREATE TABLE IF NOT EXISTS booking_db.cancellations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    booking_id BIGINT NOT NULL,
    cancelled_by BIGINT NULL,
    reason VARCHAR(500) NOT NULL,
    cancelled_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_cancellations_booking (booking_id),
    CONSTRAINT fk_cancellations_booking
        FOREIGN KEY (booking_id) REFERENCES booking_db.bookings (id)
        ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
