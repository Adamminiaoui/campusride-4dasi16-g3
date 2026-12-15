-- Booking schema for booking_db. Matches what JPA (ddl-auto=update) creates,
-- so a teammate can build the tables without starting the service first.
-- Run this file, then 001_create_cancellations.sql.
CREATE TABLE IF NOT EXISTS booking_db.bookings (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ride_id BIGINT NOT NULL,
    driver_id BIGINT NOT NULL,
    passenger_id BIGINT NOT NULL,
    seats INT NOT NULL,
    total_price DECIMAL(12,2) NOT NULL,
    status ENUM('CANCELLED','COMPLETED','CONFIRMED','PENDING') NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS booking_db.booking_status_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    booking_id BIGINT NOT NULL,
    previous_status ENUM('CANCELLED','COMPLETED','CONFIRMED','PENDING') NULL,
    new_status ENUM('CANCELLED','COMPLETED','CONFIRMED','PENDING') NOT NULL,
    changed_by BIGINT NOT NULL,
    changed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_history_booking (booking_id),
    CONSTRAINT fk_history_booking
        FOREIGN KEY (booking_id) REFERENCES booking_db.bookings (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
