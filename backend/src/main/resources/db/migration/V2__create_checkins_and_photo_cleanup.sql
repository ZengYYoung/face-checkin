CREATE TABLE check_in_requests (
    request_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    photo_digest BINARY(32) NOT NULL,
    attempt_token CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    lease_until DATETIME(6) NULL,
    PRIMARY KEY (request_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE checkins (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    attendance_date DATE NOT NULL,
    received_at DATETIME(6) NOT NULL,
    masked_name VARCHAR(16) NOT NULL,
    snapshot_first_at DATETIME(6) NOT NULL,
    snapshot_last_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_checkins_request UNIQUE (request_id),
    CONSTRAINT fk_checkins_request FOREIGN KEY (request_id) REFERENCES check_in_requests (request_id),
    CONSTRAINT fk_checkins_user FOREIGN KEY (user_id) REFERENCES users (id),
    INDEX idx_checkins_user_day (user_id, attendance_date, received_at),
    INDEX idx_checkins_day_user (attendance_date, user_id, received_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE photo_cleanup (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    photo_path VARCHAR(512) NOT NULL,
    face_id VARCHAR(255) COLLATE utf8mb4_bin NULL,
    claimed BOOLEAN NOT NULL DEFAULT FALSE,
    retry_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_photo_cleanup_retry (retry_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
