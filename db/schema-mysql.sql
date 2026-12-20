-- CampusResolve Optional MySQL Schema v2 (MySQL 8+)
-- Enable by setting environment variables:
--   CAMPUSRESOLVE_DB_TYPE=mysql
--   CAMPUSRESOLVE_MYSQL_URL=jdbc:mysql://localhost:3306/campusresolve?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
--   CAMPUSRESOLVE_MYSQL_USER=your_username
--   CAMPUSRESOLVE_MYSQL_PASSWORD=your_password

CREATE DATABASE IF NOT EXISTS campusresolve
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE campusresolve;

CREATE TABLE IF NOT EXISTS users (
    user_id VARCHAR(32) PRIMARY KEY,
    full_name VARCHAR(128) NOT NULL,
    role VARCHAR(32) NOT NULL,
    department VARCHAR(128) NOT NULL DEFAULT '',
    password_hash VARCHAR(255) NOT NULL,
    is_demo TINYINT(1) NOT NULL DEFAULT 0,
    created_at VARCHAR(40) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS complaints (
    id VARCHAR(32) PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    building VARCHAR(128) NOT NULL,
    floor VARCHAR(64) NOT NULL DEFAULT '',
    room_number VARCHAR(64) NOT NULL DEFAULT '',
    location VARCHAR(128) NOT NULL,
    submitted_at VARCHAR(40) NOT NULL,
    submitted_by_user_id VARCHAR(32),
    category VARCHAR(64) NOT NULL,
    suggested_priority VARCHAR(16) NOT NULL,
    final_priority VARCHAR(16) NOT NULL,
    priority_reason TEXT NOT NULL,
    priority_reviewed TINYINT(1) NOT NULL DEFAULT 0,
    status VARCHAR(24) NOT NULL DEFAULT 'Pending',
    assigned_to_user_id VARCHAR(32),
    resolution_remarks TEXT NOT NULL,
    duplicate_of_ids VARCHAR(512) NOT NULL DEFAULT '',
    max_similarity DOUBLE NOT NULL DEFAULT 0.0,
    resolved_at VARCHAR(40),
    is_demo TINYINT(1) NOT NULL DEFAULT 0,
    updated_at VARCHAR(40) NOT NULL,
    INDEX idx_complaints_status (status),
    INDEX idx_complaints_category (category),
    INDEX idx_complaints_priority (final_priority),
    INDEX idx_complaints_building (building),
    INDEX idx_complaints_submitter (submitted_by_user_id),
    INDEX idx_complaints_assignee (assigned_to_user_id),
    CONSTRAINT fk_complaints_submitter FOREIGN KEY (submitted_by_user_id) REFERENCES users(user_id),
    CONSTRAINT fk_complaints_assignee FOREIGN KEY (assigned_to_user_id) REFERENCES users(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS maintenance_assignments (
    assignment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    complaint_id VARCHAR(32) NOT NULL,
    assigned_to_user_id VARCHAR(32) NOT NULL,
    assigned_by_user_id VARCHAR(32) NOT NULL,
    assigned_at VARCHAR(40) NOT NULL,
    note TEXT NOT NULL,
    active TINYINT(1) NOT NULL DEFAULT 1,
    INDEX idx_assignments_complaint_id (complaint_id),
    INDEX idx_assignments_staff (assigned_to_user_id),
    CONSTRAINT fk_assignments_complaint FOREIGN KEY (complaint_id) REFERENCES complaints(id) ON DELETE CASCADE,
    CONSTRAINT fk_assignments_staff FOREIGN KEY (assigned_to_user_id) REFERENCES users(user_id),
    CONSTRAINT fk_assignments_admin FOREIGN KEY (assigned_by_user_id) REFERENCES users(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS resolution_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    complaint_id VARCHAR(32) NOT NULL,
    event_time VARCHAR(40) NOT NULL,
    old_status VARCHAR(24),
    new_status VARCHAR(24) NOT NULL,
    note TEXT NOT NULL,
    actor_user_id VARCHAR(32),
    INDEX idx_history_complaint_id (complaint_id),
    CONSTRAINT fk_history_complaint FOREIGN KEY (complaint_id) REFERENCES complaints(id) ON DELETE CASCADE,
    CONSTRAINT fk_history_actor FOREIGN KEY (actor_user_id) REFERENCES users(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS app_settings (
    setting_key VARCHAR(64) PRIMARY KEY,
    setting_value TEXT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
