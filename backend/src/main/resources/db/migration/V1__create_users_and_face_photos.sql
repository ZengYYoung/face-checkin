CREATE TABLE users (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    student_no VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(64) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('STUDENT', 'ADMIN') NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_student_no UNIQUE (student_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE face_photos (
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    face_id VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,
    photo_path VARCHAR(512) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id),
    CONSTRAINT uk_face_photos_face_id UNIQUE (face_id),
    CONSTRAINT fk_face_photos_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
