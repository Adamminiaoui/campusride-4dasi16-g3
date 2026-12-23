-- Tables de base (entites Review, Report, Reputation). A executer avant V001.
CREATE TABLE IF NOT EXISTS reviews (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    ride_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    target_user_id BIGINT NOT NULL,
    rating INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_review_ride_author_target UNIQUE (ride_id, author_id, target_user_id),
    INDEX ix_review_target (target_user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS reports (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version BIGINT NULL,
    review_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_report_review_reporter UNIQUE (review_id, reporter_id),
    CONSTRAINT fk_report_review FOREIGN KEY (review_id) REFERENCES reviews(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS reputations (
    user_id BIGINT NOT NULL PRIMARY KEY,
    average_rating DECIMAL(3,2) NOT NULL,
    review_count INT NOT NULL
) ENGINE=InnoDB;
