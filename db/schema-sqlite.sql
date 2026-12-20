-- CampusResolve SQLite Schema v2 (Role-Based Access Control + Complaint Lifecycle)
-- Default zero-configuration local storage with foreign keys enabled.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS users (
    user_id TEXT PRIMARY KEY,
    full_name TEXT NOT NULL,
    role TEXT NOT NULL,                    -- STUDENT_FACULTY | ADMIN | MAINTENANCE_STAFF
    department TEXT NOT NULL DEFAULT '',
    password_hash TEXT NOT NULL,           -- PBKDF2WithHmacSHA256 (iterations:salt:hash)
    is_demo INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS complaints (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    building TEXT NOT NULL,
    floor TEXT NOT NULL DEFAULT '',
    room_number TEXT NOT NULL DEFAULT '',
    location TEXT NOT NULL,
    submitted_at TEXT NOT NULL,
    submitted_by_user_id TEXT,
    category TEXT NOT NULL,
    suggested_priority TEXT NOT NULL,
    final_priority TEXT NOT NULL,
    priority_reason TEXT NOT NULL,
    priority_reviewed INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'Pending',
    assigned_to_user_id TEXT,
    resolution_remarks TEXT NOT NULL DEFAULT '',
    duplicate_of_ids TEXT NOT NULL DEFAULT '',
    max_similarity REAL NOT NULL DEFAULT 0.0,
    resolved_at TEXT,
    is_demo INTEGER NOT NULL DEFAULT 0,
    updated_at TEXT NOT NULL,
    FOREIGN KEY (submitted_by_user_id) REFERENCES users(user_id),
    FOREIGN KEY (assigned_to_user_id) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS maintenance_assignments (
    assignment_id INTEGER PRIMARY KEY AUTOINCREMENT,
    complaint_id TEXT NOT NULL,
    assigned_to_user_id TEXT NOT NULL,
    assigned_by_user_id TEXT NOT NULL,
    assigned_at TEXT NOT NULL,
    note TEXT NOT NULL DEFAULT '',
    active INTEGER NOT NULL DEFAULT 1,
    FOREIGN KEY (complaint_id) REFERENCES complaints(id) ON DELETE CASCADE,
    FOREIGN KEY (assigned_to_user_id) REFERENCES users(user_id),
    FOREIGN KEY (assigned_by_user_id) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS resolution_history (
    history_id INTEGER PRIMARY KEY AUTOINCREMENT,
    complaint_id TEXT NOT NULL,
    event_time TEXT NOT NULL,
    old_status TEXT,
    new_status TEXT NOT NULL,
    note TEXT NOT NULL,
    actor_user_id TEXT,
    FOREIGN KEY (complaint_id) REFERENCES complaints(id) ON DELETE CASCADE,
    FOREIGN KEY (actor_user_id) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS app_settings (
    setting_key TEXT PRIMARY KEY,
    setting_value TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_complaints_status ON complaints(status);
CREATE INDEX IF NOT EXISTS idx_complaints_category ON complaints(category);
CREATE INDEX IF NOT EXISTS idx_complaints_priority ON complaints(final_priority);
CREATE INDEX IF NOT EXISTS idx_complaints_building ON complaints(building);
CREATE INDEX IF NOT EXISTS idx_complaints_submitter ON complaints(submitted_by_user_id);
CREATE INDEX IF NOT EXISTS idx_complaints_assignee ON complaints(assigned_to_user_id);
CREATE INDEX IF NOT EXISTS idx_assignments_complaint_id ON maintenance_assignments(complaint_id);
CREATE INDEX IF NOT EXISTS idx_assignments_staff ON maintenance_assignments(assigned_to_user_id);
CREATE INDEX IF NOT EXISTS idx_history_complaint_id ON resolution_history(complaint_id);
