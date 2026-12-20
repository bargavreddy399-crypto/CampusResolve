package com.campusresolve.db;

import com.campusresolve.config.DatabaseConfig;
import com.campusresolve.model.UserRole;
import com.campusresolve.security.PasswordHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Manages JDBC connections, automatic SQLite backups before schema migrations,
 * non-destructive schema upgrades, and clearly labeled synthetic demo data seeding.
 */
public class DatabaseManager {

    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter BAK_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DatabaseConfig config;
    private Connection keepAliveMemoryConnection;
    private Path lastBackupPath;

    public DatabaseManager(DatabaseConfig config) {
        this.config = config;
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    public Path getLastBackupPath() {
        return lastBackupPath;
    }

    public Connection openConnection() throws SQLException {
        if (config.getJdbcUrl().equals("jdbc:sqlite::memory:")) {
            if (keepAliveMemoryConnection == null || keepAliveMemoryConnection.isClosed()) {
                keepAliveMemoryConnection = DriverManager.getConnection(config.getJdbcUrl());
                enableSqlitePragmas(keepAliveMemoryConnection);
            }
            return keepAliveMemoryConnection;
        }

        if (config.isMySql()) {
            return DriverManager.getConnection(config.getJdbcUrl(), config.getUsername(), config.getPassword());
        }

        Connection conn = DriverManager.getConnection(config.getJdbcUrl());
        enableSqlitePragmas(conn);
        return conn;
    }

    public void closeSafely(Connection conn) {
        if (conn == null || conn == keepAliveMemoryConnection) {
            return;
        }
        try {
            conn.close();
        } catch (SQLException ignored) {
            // Best effort
        }
    }

    public void shutdown() {
        if (keepAliveMemoryConnection != null) {
            try {
                keepAliveMemoryConnection.close();
            } catch (SQLException ignored) {
                // ignore
            }
            keepAliveMemoryConnection = null;
        }
    }

    private void enableSqlitePragmas(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON");
            stmt.execute("PRAGMA busy_timeout = 5000");
        }
    }

    public void initialize() throws SQLException {
        ensureSqliteParentDir();

        // Check whether a migration is needed on an existing file DB and back it up first.
        boolean sqliteFileExists = isExistingSqliteFile();
        if (sqliteFileExists) {
            Connection checkConn = openConnection();
            boolean needsMigration = false;
            try {
                needsMigration = !tableExists(checkConn, "users")
                        || !tableExists(checkConn, "maintenance_assignments")
                        || !getColumnNames(checkConn, "complaints").contains("submitted_by_user_id")
                        || !getColumnNames(checkConn, "complaints").contains("assigned_to_user_id")
                        || !getColumnNames(checkConn, "complaints").contains("resolution_remarks")
                        || !getColumnNames(checkConn, "resolution_history").contains("actor_user_id");
            } finally {
                closeSafely(checkConn);
            }
            if (needsMigration) {
                backupSqliteFile();
            }
        }

        Connection conn = openConnection();
        try {
            createSchema(conn);
            migrateExistingTables(conn);
            seedDemoUsersIfMissing(conn);
            if (countComplaints(conn) == 0) {
                seedSyntheticDemoData(conn);
            } else {
                backfillLegacyComplaints(conn);
            }
        } finally {
            closeSafely(conn);
        }
    }

    private boolean isExistingSqliteFile() {
        if (config.isMySql() || config.getJdbcUrl().contains(":memory:")) {
            return false;
        }
        Path p = sqliteFilePath();
        return p != null && Files.exists(p);
    }

    private Path sqliteFilePath() {
        String prefix = "jdbc:sqlite:";
        if (!config.getJdbcUrl().startsWith(prefix)) {
            return null;
        }
        String raw = config.getJdbcUrl().substring(prefix.length());
        return raw.equals(":memory:") ? null : Path.of(raw).toAbsolutePath();
    }

    public Path backupSqliteFile() {
        Path dbFile = sqliteFilePath();
        if (dbFile == null || !Files.exists(dbFile)) {
            return null;
        }
        Path backup = dbFile.resolveSibling(dbFile.getFileName() + ".bak-" + LocalDateTime.now().format(BAK_FMT));
        try {
            Files.copy(dbFile, backup, StandardCopyOption.REPLACE_EXISTING);
            lastBackupPath = backup;
            return backup;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to create pre-migration SQLite backup: " + backup, ex);
        }
    }

    private void ensureSqliteParentDir() {
        Path dbFile = sqliteFilePath();
        if (dbFile == null) {
            return;
        }
        Path parent = dbFile.getParent();
        if (parent != null && !Files.exists(parent)) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new IllegalStateException("Could not create database directory: " + parent, e);
            }
        }
    }

    private boolean tableExists(Connection conn, String tableName) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        try (ResultSet rs = meta.getTables(null, null, tableName, null)) {
            if (rs.next()) return true;
        }
        try (ResultSet rs = meta.getTables(null, null, tableName.toUpperCase(Locale.ROOT), null)) {
            return rs.next();
        }
    }

    private Set<String> getColumnNames(Connection conn, String tableName) throws SQLException {
        Set<String> cols = new HashSet<>();
        if (config.isMySql()) {
            DatabaseMetaData meta = conn.getMetaData();
            try (ResultSet rs = meta.getColumns(null, null, tableName, null)) {
                while (rs.next()) {
                    cols.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
        } else {
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("PRAGMA table_info(" + tableName + ")")) {
                while (rs.next()) {
                    cols.add(rs.getString("name").toLowerCase(Locale.ROOT));
                }
            }
        }
        return cols;
    }

    private void createSchema(Connection conn) throws SQLException {
        String usersTable = config.isMySql()
                ? """
                CREATE TABLE IF NOT EXISTS users (
                    user_id VARCHAR(32) PRIMARY KEY,
                    full_name VARCHAR(128) NOT NULL,
                    role VARCHAR(32) NOT NULL,
                    department VARCHAR(128) NOT NULL DEFAULT '',
                    password_hash VARCHAR(255) NOT NULL,
                    is_demo TINYINT(1) NOT NULL DEFAULT 0,
                    created_at VARCHAR(40) NOT NULL
                )
                """
                : """
                CREATE TABLE IF NOT EXISTS users (
                    user_id TEXT PRIMARY KEY,
                    full_name TEXT NOT NULL,
                    role TEXT NOT NULL,
                    department TEXT NOT NULL DEFAULT '',
                    password_hash TEXT NOT NULL,
                    is_demo INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL
                )
                """;

        String complaintsTable = config.isMySql()
                ? """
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
                    CONSTRAINT fk_complaints_submitter FOREIGN KEY (submitted_by_user_id) REFERENCES users(user_id),
                    CONSTRAINT fk_complaints_assignee FOREIGN KEY (assigned_to_user_id) REFERENCES users(user_id)
                )
                """
                : """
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
                )
                """;

        String assignmentsTable = config.isMySql()
                ? """
                CREATE TABLE IF NOT EXISTS maintenance_assignments (
                    assignment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    complaint_id VARCHAR(32) NOT NULL,
                    assigned_to_user_id VARCHAR(32) NOT NULL,
                    assigned_by_user_id VARCHAR(32) NOT NULL,
                    assigned_at VARCHAR(40) NOT NULL,
                    note TEXT NOT NULL,
                    active TINYINT(1) NOT NULL DEFAULT 1,
                    CONSTRAINT fk_assignments_complaint FOREIGN KEY (complaint_id) REFERENCES complaints(id) ON DELETE CASCADE,
                    CONSTRAINT fk_assignments_staff FOREIGN KEY (assigned_to_user_id) REFERENCES users(user_id),
                    CONSTRAINT fk_assignments_admin FOREIGN KEY (assigned_by_user_id) REFERENCES users(user_id)
                )
                """
                : """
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
                )
                """;

        String historyTable = config.isMySql()
                ? """
                CREATE TABLE IF NOT EXISTS resolution_history (
                    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    complaint_id VARCHAR(32) NOT NULL,
                    event_time VARCHAR(40) NOT NULL,
                    old_status VARCHAR(24),
                    new_status VARCHAR(24) NOT NULL,
                    note TEXT NOT NULL,
                    actor_user_id VARCHAR(32),
                    CONSTRAINT fk_history_complaint FOREIGN KEY (complaint_id) REFERENCES complaints(id) ON DELETE CASCADE,
                    CONSTRAINT fk_history_actor FOREIGN KEY (actor_user_id) REFERENCES users(user_id)
                )
                """
                : """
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
                )
                """;

        String settingsTable = config.isMySql()
                ? """
                CREATE TABLE IF NOT EXISTS app_settings (
                    setting_key VARCHAR(64) PRIMARY KEY,
                    setting_value TEXT NOT NULL
                )
                """
                : """
                CREATE TABLE IF NOT EXISTS app_settings (
                    setting_key TEXT PRIMARY KEY,
                    setting_value TEXT NOT NULL
                )
                """;

        try (Statement stmt = conn.createStatement()) {
            stmt.execute(usersTable);
            stmt.execute(complaintsTable);
            stmt.execute(assignmentsTable);
            stmt.execute(historyTable);
            stmt.execute(settingsTable);
        }
    }

    private void migrateExistingTables(Connection conn) throws SQLException {
        Set<String> complaintCols = getColumnNames(conn, "complaints");
        addColumnIfMissing(conn, "complaints", complaintCols, "floor",
                config.isMySql() ? "VARCHAR(64) NOT NULL DEFAULT ''" : "TEXT NOT NULL DEFAULT ''");
        addColumnIfMissing(conn, "complaints", complaintCols, "room_number",
                config.isMySql() ? "VARCHAR(64) NOT NULL DEFAULT ''" : "TEXT NOT NULL DEFAULT ''");
        addColumnIfMissing(conn, "complaints", complaintCols, "submitted_by_user_id",
                config.isMySql() ? "VARCHAR(32)" : "TEXT");
        addColumnIfMissing(conn, "complaints", complaintCols, "assigned_to_user_id",
                config.isMySql() ? "VARCHAR(32)" : "TEXT");
        addColumnIfMissing(conn, "complaints", complaintCols, "resolution_remarks",
                config.isMySql() ? "TEXT" : "TEXT NOT NULL DEFAULT ''");

        Set<String> histCols = getColumnNames(conn, "resolution_history");
        addColumnIfMissing(conn, "resolution_history", histCols, "actor_user_id",
                config.isMySql() ? "VARCHAR(32)" : "TEXT");

        // Ensure helpful indexes exist on SQLite
        if (!config.isMySql()) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_complaints_status ON complaints(status)");
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_complaints_category ON complaints(category)");
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_complaints_priority ON complaints(final_priority)");
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_complaints_submitter ON complaints(submitted_by_user_id)");
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_complaints_assignee ON complaints(assigned_to_user_id)");
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_assignments_complaint_id ON maintenance_assignments(complaint_id)");
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_assignments_staff ON maintenance_assignments(assigned_to_user_id)");
            }
        }
    }

    private void addColumnIfMissing(Connection conn, String table, Set<String> existingCols,
                                    String columnName, String columnDef) throws SQLException {
        if (!existingCols.contains(columnName.toLowerCase(Locale.ROOT))) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + columnName + " " + columnDef);
            }
        }
    }

    private void seedDemoUsersIfMissing(Connection conn) throws SQLException {
        String now = LocalDateTime.now().format(ISO_FMT);
        Object[][] demoUsers = new Object[][]{
                {"STU-1001", "Aarav Sharma", UserRole.STUDENT_FACULTY.name(), "Computer Science", "Student@123"},
                {"FAC-2001", "Dr. Meera Nair", UserRole.STUDENT_FACULTY.name(), "Physics Dept.", "Faculty@123"},
                {"ADMIN-01", "Priya Verma", UserRole.ADMIN.name(), "Campus Administration", "Admin@123"},
                {"STAFF-01", "Ramesh Kumar", UserRole.MAINTENANCE_STAFF.name(), "Electrical & Classroom", "Staff@123"},
                {"STAFF-02", "Sunil Yadav", UserRole.MAINTENANCE_STAFF.name(), "Plumbing & Cleanliness", "Staff@123"},
                {"STAFF-03", "Kiran Patel", UserRole.MAINTENANCE_STAFF.name(), "Network & Safety", "Staff@123"},
        };

        String checkSql = "SELECT 1 FROM users WHERE user_id = ?";
        String insertSql = """
                INSERT INTO users (user_id, full_name, role, department, password_hash, is_demo, created_at)
                VALUES (?, ?, ?, ?, ?, 1, ?)
                """;

        try (PreparedStatement check = conn.prepareStatement(checkSql);
             PreparedStatement insert = conn.prepareStatement(insertSql)) {
            for (Object[] u : demoUsers) {
                String uid = (String) u[0];
                check.setString(1, uid);
                boolean exists;
                try (ResultSet rs = check.executeQuery()) {
                    exists = rs.next();
                }
                if (!exists) {
                    insert.setString(1, uid);
                    insert.setString(2, (String) u[1]);
                    insert.setString(3, (String) u[2]);
                    insert.setString(4, (String) u[3]);
                    insert.setString(5, PasswordHasher.hash((String) u[4]));
                    insert.setString(6, now);
                    insert.executeUpdate();
                }
            }
        }
    }

    private void backfillLegacyComplaints(Connection conn) throws SQLException {
        // Preserve every existing record while linking null submitters & assigning demo staff cleanly.
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE complaints SET submitted_by_user_id = ? WHERE submitted_by_user_id IS NULL OR submitted_by_user_id = ''")) {
            ps.setString(1, "STU-1001");
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE complaints SET resolution_remarks = '' WHERE resolution_remarks IS NULL")) {
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE complaints SET floor = '' WHERE floor IS NULL")) {
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE complaints SET room_number = '' WHERE room_number IS NULL")) {
            ps.executeUpdate();
        }

        // Seed realistic staff assignments for existing synthetic demo records lacking an assignment.
        int existingAssignments;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM maintenance_assignments")) {
            existingAssignments = rs.next() ? rs.getInt(1) : 0;
        }
        if (existingAssignments == 0) {
            seedDemoAssignmentsAndRemarks(conn);
        }
    }

    private int countComplaints(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM complaints")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public int resetAndSeedDemoData() throws SQLException {
        Connection conn = openConnection();
        try {
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("DELETE FROM maintenance_assignments");
                stmt.execute("DELETE FROM resolution_history");
                stmt.execute("DELETE FROM complaints");
            }
            seedDemoUsersIfMissing(conn);
            int inserted = seedSyntheticDemoData(conn);
            conn.commit();
            return inserted;
        } catch (SQLException ex) {
            try { conn.rollback(); } catch (SQLException ignored) {}
            throw ex;
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
            closeSafely(conn);
        }
    }

    private int seedSyntheticDemoData(Connection conn) throws SQLException {
        Path demoFile = Path.of("data", "synthetic_complaints.json");
        JsonNode root = null;
        try {
            if (Files.exists(demoFile)) {
                String json = Files.readString(demoFile, StandardCharsets.UTF_8);
                root = MAPPER.readTree(json);
            } else {
                try (InputStream is = DatabaseManager.class.getResourceAsStream("/synthetic_complaints.json")) {
                    if (is != null) {
                        root = MAPPER.readTree(is);
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read synthetic demo dataset.", e);
        }

        if (root == null || !root.has("complaints") || !root.get("complaints").isArray()) {
            return 0;
        }

        String insertComplaint = """
                INSERT INTO complaints (
                    id, title, description, building, floor, room_number, location, submitted_at,
                    submitted_by_user_id, category, suggested_priority, final_priority, priority_reason,
                    priority_reviewed, status, assigned_to_user_id, resolution_remarks,
                    duplicate_of_ids, max_similarity, resolved_at, is_demo, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        String insertHistory = """
                INSERT INTO resolution_history (complaint_id, event_time, old_status, new_status, note, actor_user_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        int count = 0;
        String now = LocalDateTime.now().format(ISO_FMT);

        try (PreparedStatement ps = conn.prepareStatement(insertComplaint);
             PreparedStatement hs = conn.prepareStatement(insertHistory)) {
            for (JsonNode node : root.get("complaints")) {
                String id = node.path("id").asText();
                String status = node.path("status").asText("Pending");
                String submittedAt = node.path("submitted_at").asText(now);
                String resolvedAt = node.path("resolved_at").isNull() ? null : node.path("resolved_at").asText(null);
                String location = node.path("location").asText("");
                String submitter = (count % 3 == 1) ? "FAC-2001" : "STU-1001";

                String dupIds = "";
                double maxSim = 0.0;
                if ("CMP-1004".equals(id)) {
                    dupIds = "CMP-1003";
                    maxSim = 0.52;
                } else if ("CMP-1006".equals(id)) {
                    dupIds = "CMP-1005";
                    maxSim = 0.62;
                }

                ps.setString(1, id);
                ps.setString(2, node.path("title").asText());
                ps.setString(3, node.path("description").asText());
                ps.setString(4, node.path("building").asText());
                ps.setString(5, guessFloor(location));
                ps.setString(6, guessRoom(location));
                ps.setString(7, location);
                ps.setString(8, submittedAt);
                ps.setString(9, submitter);
                ps.setString(10, node.path("category").asText("Other"));
                ps.setString(11, node.path("suggested_priority").asText("Low"));
                ps.setString(12, node.path("final_priority").asText("Low"));
                ps.setString(13, node.path("priority_reason").asText(""));
                ps.setInt(14, node.path("priority_reviewed").asBoolean(false) ? 1 : 0);
                ps.setString(15, status);
                ps.setString(16, null);
                ps.setString(17, "");
                ps.setString(18, dupIds);
                ps.setDouble(19, maxSim);
                ps.setString(20, resolvedAt);
                ps.setInt(21, 1);
                ps.setString(22, resolvedAt != null ? resolvedAt : submittedAt);
                ps.executeUpdate();

                hs.setString(1, id);
                hs.setString(2, submittedAt);
                hs.setString(3, null);
                hs.setString(4, "Pending");
                hs.setString(5, "Synthetic demo complaint submitted by " + submitter + ".");
                hs.setString(6, submitter);
                hs.executeUpdate();

                if ("In Progress".equals(status)) {
                    hs.setString(1, id);
                    hs.setString(2, submittedAt);
                    hs.setString(3, "Pending");
                    hs.setString(4, "In Progress");
                    hs.setString(5, "Assigned to campus maintenance team (demo history).");
                    hs.setString(6, "ADMIN-01");
                    hs.executeUpdate();
                } else if ("Resolved".equals(status)) {
                    hs.setString(1, id);
                    hs.setString(2, submittedAt);
                    hs.setString(3, "Pending");
                    hs.setString(4, "In Progress");
                    hs.setString(5, "Technician dispatched (demo history).");
                    hs.setString(6, "ADMIN-01");
                    hs.executeUpdate();

                    hs.setString(1, id);
                    hs.setString(2, resolvedAt != null ? resolvedAt : submittedAt);
                    hs.setString(3, "In Progress");
                    hs.setString(4, "Resolved");
                    hs.setString(5, "Issue repaired and verified (demo history).");
                    hs.setString(6, "ADMIN-01");
                    hs.executeUpdate();
                }
                count++;
            }
        }

        seedDemoAssignmentsAndRemarks(conn);
        return count;
    }

    private void seedDemoAssignmentsAndRemarks(Connection conn) throws SQLException {
        // Assign representative synthetic complaints to demo staff so Staff Portal is immediately useful.
        Object[][] assignments = new Object[][]{
                {"CMP-1001", "STAFF-01", "Inspect exposed stairwell switchboard immediately.", ""},
                {"CMP-1002", "STAFF-01", "Replace flickering tube lights in Lecture Hall 204.", "Replaced both 20W LED tubes and ballast; tested for 15 minutes."},
                {"CMP-1003", "STAFF-02", "Shut main valve and repair burst ground floor pipe.", ""},
                {"CMP-1005", "STAFF-03", "Reset library 3rd floor access point.", "Restarted AP-LIB-3F and replaced patch cable; Wi-Fi signal restored."},
                {"CMP-1008", "STAFF-01", "Repair bent HDMI port in Seminar Hall 1.", "Installed new HDMI wall faceplate and verified laptop projection."},
                {"CMP-1009", "STAFF-01", "Repair jammed room door lock in Hostel Wing C 312.", ""},
                {"CMP-1010", "STAFF-03", "Replace dark emergency exit light above rear auditorium door.", ""},
                {"CMP-1014", "STAFF-03", "Check unstable LAN wall jack in Computer Lab 2.", ""},
                {"CMP-1015", "STAFF-02", "Clean dusty vents and corridor glass.", "Housekeeping completed full vent dusting and window cleaning."},
        };

        String now = LocalDateTime.now().format(ISO_FMT);
        String updateComplaint = """
                UPDATE complaints SET assigned_to_user_id = ?, resolution_remarks = CASE
                    WHEN resolution_remarks = '' OR resolution_remarks IS NULL THEN ?
                    ELSE resolution_remarks END
                WHERE id = ?
                """;
        String insertAssign = """
                INSERT INTO maintenance_assignments (complaint_id, assigned_to_user_id, assigned_by_user_id, assigned_at, note, active)
                VALUES (?, ?, 'ADMIN-01', ?, ?, 1)
                """;

        try (PreparedStatement check = conn.prepareStatement("SELECT 1 FROM complaints WHERE id = ?");
             PreparedStatement upd = conn.prepareStatement(updateComplaint);
             PreparedStatement ins = conn.prepareStatement(insertAssign)) {
            for (Object[] a : assignments) {
                String cid = (String) a[0];
                check.setString(1, cid);
                boolean exists;
                try (ResultSet rs = check.executeQuery()) {
                    exists = rs.next();
                }
                if (!exists) continue;

                upd.setString(1, (String) a[1]);
                upd.setString(2, (String) a[3]);
                upd.setString(3, cid);
                upd.executeUpdate();

                ins.setString(1, cid);
                ins.setString(2, (String) a[1]);
                ins.setString(3, now);
                ins.setString(4, (String) a[2]);
                ins.executeUpdate();
            }
        }
    }

    private String guessFloor(String location) {
        if (location == null) return "";
        String lower = location.toLowerCase(Locale.ROOT);
        if (lower.contains("ground")) return "Ground Floor";
        if (lower.contains("1st") || lower.contains("first")) return "1st Floor";
        if (lower.contains("2nd") || lower.contains("second")) return "2nd Floor";
        if (lower.contains("3rd") || lower.contains("third")) return "3rd Floor";
        if (lower.contains("courtyard") || lower.contains("outer")) return "Outdoor / Courtyard";
        return "";
    }

    private String guessRoom(String location) {
        if (location == null) return "";
        if (location.toLowerCase(Locale.ROOT).contains("room") || location.toLowerCase(Locale.ROOT).contains("hall")
                || location.toLowerCase(Locale.ROOT).contains("lab")) {
            return location;
        }
        return "";
    }
}
