package com.campusresolve.repository;

import com.campusresolve.config.AppSettings;
import com.campusresolve.db.DatabaseManager;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.ComplaintStatus;
import com.campusresolve.model.MaintenanceAssignment;
import com.campusresolve.model.ResolutionEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JDBC repository using prepared statements for complaints, assignments,
 * resolution history, and application settings.
 */
public class ComplaintRepository {

    public static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final String BASE_SELECT = """
            SELECT c.*,
                   su.full_name AS submitted_by_name,
                   au.full_name AS assigned_to_name
            FROM complaints c
            LEFT JOIN users su ON c.submitted_by_user_id = su.user_id
            LEFT JOIN users au ON c.assigned_to_user_id = au.user_id
            """;

    private final DatabaseManager dbManager;

    public ComplaintRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public String generateNextId() throws SQLException {
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM complaints");
             ResultSet rs = ps.executeQuery()) {
            int maxNum = 1000;
            while (rs.next()) {
                String id = rs.getString(1);
                if (id != null && id.startsWith("CMP-")) {
                    try {
                        int num = Integer.parseInt(id.substring(4).trim());
                        if (num > maxNum) {
                            maxNum = num;
                        }
                    } catch (NumberFormatException ignored) {
                        // ignore custom IDs
                    }
                }
            }
            return "CMP-" + (maxNum + 1);
        } finally {
            dbManager.closeSafely(conn);
        }
    }

    public Complaint insert(Complaint complaint) throws SQLException {
        if (complaint.getId() == null || complaint.getId().isBlank()) {
            complaint.setId(generateNextId());
        }
        String now = LocalDateTime.now().format(ISO_FMT);
        if (complaint.getSubmittedAt() == null || complaint.getSubmittedAt().isBlank()) {
            complaint.setSubmittedAt(now);
        }
        complaint.setUpdatedAt(now);

        String sql = """
                INSERT INTO complaints (
                    id, title, description, building, floor, room_number, location, submitted_at,
                    submitted_by_user_id, category, suggested_priority, final_priority, priority_reason,
                    priority_reviewed, status, assigned_to_user_id, resolution_remarks,
                    duplicate_of_ids, max_similarity, resolved_at, is_demo, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        Connection conn = dbManager.openConnection();
        try {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, complaint.getId());
                ps.setString(2, complaint.getTitle());
                ps.setString(3, complaint.getDescription());
                ps.setString(4, complaint.getBuilding());
                ps.setString(5, complaint.getFloor());
                ps.setString(6, complaint.getRoomNumber());
                ps.setString(7, complaint.getLocation());
                ps.setString(8, complaint.getSubmittedAt());
                ps.setString(9, blankToNull(complaint.getSubmittedByUserId()));
                ps.setString(10, complaint.getCategory());
                ps.setString(11, complaint.getSuggestedPriority());
                ps.setString(12, complaint.getFinalPriority());
                ps.setString(13, complaint.getPriorityReason());
                ps.setInt(14, complaint.isPriorityReviewed() ? 1 : 0);
                ps.setString(15, complaint.getStatus());
                ps.setString(16, blankToNull(complaint.getAssignedToUserId()));
                ps.setString(17, complaint.getResolutionRemarks());
                ps.setString(18, complaint.getDuplicateOfIds());
                ps.setDouble(19, complaint.getMaxSimilarity());
                ps.setString(20, complaint.getResolvedAt());
                ps.setInt(21, complaint.isDemo() ? 1 : 0);
                ps.setString(22, complaint.getUpdatedAt());
                ps.executeUpdate();
            }

            String actor = blankToNull(complaint.getSubmittedByUserId());
            String note = complaint.isPriorityReviewed()
                    ? "Complaint registered with human-reviewed priority: " + complaint.getFinalPriority() + "."
                    : "Complaint registered (suggested priority pending admin review: " + complaint.getSuggestedPriority() + ").";
            insertHistoryInternal(conn, complaint.getId(), now, null, complaint.getStatus(), note, actor);
            conn.commit();
            return complaint;
        } catch (SQLException ex) {
            try { conn.rollback(); } catch (SQLException ignored) {}
            throw ex;
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
            dbManager.closeSafely(conn);
        }
    }

    public void update(Complaint complaint, String oldStatus, String historyNote) throws SQLException {
        update(complaint, oldStatus, historyNote, null);
    }

    public void update(Complaint complaint, String oldStatus, String historyNote, String actorUserId) throws SQLException {
        String now = LocalDateTime.now().format(ISO_FMT);
        complaint.setUpdatedAt(now);

        if (ComplaintStatus.RESOLVED.getLabel().equals(complaint.getStatus())) {
            if (complaint.getResolvedAt() == null || complaint.getResolvedAt().isBlank()) {
                complaint.setResolvedAt(now);
            }
        } else {
            complaint.setResolvedAt(null);
        }

        String sql = """
                UPDATE complaints SET
                    title = ?,
                    description = ?,
                    building = ?,
                    floor = ?,
                    room_number = ?,
                    location = ?,
                    category = ?,
                    suggested_priority = ?,
                    final_priority = ?,
                    priority_reason = ?,
                    priority_reviewed = ?,
                    status = ?,
                    assigned_to_user_id = ?,
                    resolution_remarks = ?,
                    duplicate_of_ids = ?,
                    max_similarity = ?,
                    resolved_at = ?,
                    updated_at = ?
                WHERE id = ?
                """;

        Connection conn = dbManager.openConnection();
        try {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, complaint.getTitle());
                ps.setString(2, complaint.getDescription());
                ps.setString(3, complaint.getBuilding());
                ps.setString(4, complaint.getFloor());
                ps.setString(5, complaint.getRoomNumber());
                ps.setString(6, complaint.getLocation());
                ps.setString(7, complaint.getCategory());
                ps.setString(8, complaint.getSuggestedPriority());
                ps.setString(9, complaint.getFinalPriority());
                ps.setString(10, complaint.getPriorityReason());
                ps.setInt(11, complaint.isPriorityReviewed() ? 1 : 0);
                ps.setString(12, complaint.getStatus());
                ps.setString(13, blankToNull(complaint.getAssignedToUserId()));
                ps.setString(14, complaint.getResolutionRemarks());
                ps.setString(15, complaint.getDuplicateOfIds());
                ps.setDouble(16, complaint.getMaxSimilarity());
                ps.setString(17, complaint.getResolvedAt());
                ps.setString(18, complaint.getUpdatedAt());
                ps.setString(19, complaint.getId());
                int affected = ps.executeUpdate();
                if (affected == 0) {
                    throw new SQLException("Complaint not found: " + complaint.getId());
                }
            }

            String finalNote = (historyNote == null || historyNote.isBlank())
                    ? "Complaint details updated."
                    : historyNote.trim();
            insertHistoryInternal(conn, complaint.getId(), now, oldStatus, complaint.getStatus(), finalNote, blankToNull(actorUserId));
            conn.commit();
        } catch (SQLException ex) {
            try { conn.rollback(); } catch (SQLException ignored) {}
            throw ex;
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
            dbManager.closeSafely(conn);
        }
    }

    public void updateStatus(String complaintId, String newStatus, String note) throws SQLException {
        updateStatus(complaintId, newStatus, note, null, null);
    }

    public void updateStatus(String complaintId, String newStatus, String note,
                             String resolutionRemarks, String actorUserId) throws SQLException {
        Optional<Complaint> existingOpt = findById(complaintId);
        if (existingOpt.isEmpty()) {
            throw new SQLException("Complaint not found: " + complaintId);
        }
        Complaint c = existingOpt.get();
        String oldStatus = c.getStatus();
        c.setStatus(newStatus);
        if (resolutionRemarks != null && !resolutionRemarks.isBlank()) {
            c.setResolutionRemarks(resolutionRemarks.trim());
        }
        String msg = (note == null || note.isBlank())
                ? "Status changed from " + oldStatus + " to " + newStatus + "."
                : note.trim();
        update(c, oldStatus, msg, actorUserId);
    }

    public void assignComplaint(String complaintId, String staffUserId, String adminUserId, String note) throws SQLException {
        String now = LocalDateTime.now().format(ISO_FMT);
        Connection conn = dbManager.openConnection();
        try {
            conn.setAutoCommit(false);
            String currentStatus;
            try (PreparedStatement find = conn.prepareStatement("SELECT status FROM complaints WHERE id = ?")) {
                find.setString(1, complaintId);
                try (ResultSet rs = find.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("Complaint not found: " + complaintId);
                    }
                    currentStatus = rs.getString(1);
                }
            }

            try (PreparedStatement deactivate = conn.prepareStatement(
                    "UPDATE maintenance_assignments SET active = 0 WHERE complaint_id = ?")) {
                deactivate.setString(1, complaintId);
                deactivate.executeUpdate();
            }

            String finalNote = (note == null || note.isBlank()) ? "Assigned for maintenance inspection." : note.trim();
            try (PreparedStatement insertAssign = conn.prepareStatement("""
                    INSERT INTO maintenance_assignments (complaint_id, assigned_to_user_id, assigned_by_user_id, assigned_at, note, active)
                    VALUES (?, ?, ?, ?, ?, 1)
                    """)) {
                insertAssign.setString(1, complaintId);
                insertAssign.setString(2, staffUserId);
                insertAssign.setString(3, adminUserId);
                insertAssign.setString(4, now);
                insertAssign.setString(5, finalNote);
                insertAssign.executeUpdate();
            }

            try (PreparedStatement updComplaint = conn.prepareStatement(
                    "UPDATE complaints SET assigned_to_user_id = ?, updated_at = ? WHERE id = ?")) {
                updComplaint.setString(1, staffUserId);
                updComplaint.setString(2, now);
                updComplaint.setString(3, complaintId);
                updComplaint.executeUpdate();
            }

            insertHistoryInternal(
                    conn,
                    complaintId,
                    now,
                    currentStatus,
                    currentStatus,
                    "Assigned to maintenance staff " + staffUserId + ": " + finalNote,
                    adminUserId
            );
            conn.commit();
        } catch (SQLException ex) {
            try { conn.rollback(); } catch (SQLException ignored) {}
            throw ex;
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
            dbManager.closeSafely(conn);
        }
    }

    public List<MaintenanceAssignment> findAssignments(String complaintId) throws SQLException {
        String sql = """
                SELECT a.*, u.full_name AS staff_name
                FROM maintenance_assignments a
                LEFT JOIN users u ON a.assigned_to_user_id = u.user_id
                WHERE a.complaint_id = ?
                ORDER BY a.assignment_id DESC
                """;
        List<MaintenanceAssignment> list = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, complaintId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new MaintenanceAssignment(
                            rs.getLong("assignment_id"),
                            rs.getString("complaint_id"),
                            rs.getString("assigned_to_user_id"),
                            rs.getString("staff_name"),
                            rs.getString("assigned_by_user_id"),
                            rs.getString("assigned_at"),
                            rs.getString("note"),
                            rs.getInt("active") == 1
                    ));
                }
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return list;
    }

    public Optional<Complaint> findById(String id) throws SQLException {
        String sql = BASE_SELECT + " WHERE c.id = ?";
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapComplaint(rs)) : Optional.empty();
            }
        } finally {
            dbManager.closeSafely(conn);
        }
    }

    public List<Complaint> findAll() throws SQLException {
        return search("", "All", "All", "All");
    }

    public List<Complaint> findBySubmitter(String userId) throws SQLException {
        String sql = BASE_SELECT + " WHERE c.submitted_by_user_id = ? ORDER BY c.submitted_at DESC, c.id DESC";
        List<Complaint> results = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapComplaint(rs));
                }
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return results;
    }

    public List<Complaint> findByAssignee(String staffUserId) throws SQLException {
        String sql = BASE_SELECT + " WHERE c.assigned_to_user_id = ? ORDER BY c.submitted_at DESC, c.id DESC";
        List<Complaint> results = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, staffUserId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapComplaint(rs));
                }
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return results;
    }

    public List<Complaint> search(String query, String category, String priority, String status) throws SQLException {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(c.id) LIKE ? OR LOWER(c.title) LIKE ? OR LOWER(c.description) LIKE ? OR LOWER(c.building) LIKE ? OR LOWER(c.location) LIKE ? OR LOWER(COALESCE(c.submitted_by_user_id,'')) LIKE ? OR LOWER(COALESCE(su.full_name,'')) LIKE ?)");
            for (int i = 0; i < 7; i++) {
                params.add(like);
            }
        }
        if (category != null && !category.isBlank() && !"All".equalsIgnoreCase(category)) {
            sql.append(" AND c.category = ?");
            params.add(category);
        }
        if (priority != null && !priority.isBlank() && !"All".equalsIgnoreCase(priority)) {
            sql.append(" AND c.final_priority = ?");
            params.add(priority);
        }
        if (status != null && !status.isBlank() && !"All".equalsIgnoreCase(status)) {
            sql.append(" AND c.status = ?");
            params.add(status);
        }
        sql.append(" ORDER BY c.submitted_at DESC, c.id DESC");

        List<Complaint> results = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapComplaint(rs));
                }
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return results;
    }

    public List<ResolutionEvent> findHistory(String complaintId) throws SQLException {
        String sql = "SELECT history_id, complaint_id, event_time, old_status, new_status, note, actor_user_id FROM resolution_history WHERE complaint_id = ? ORDER BY history_id DESC";
        List<ResolutionEvent> events = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, complaintId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    events.add(new ResolutionEvent(
                            rs.getLong("history_id"),
                            rs.getString("complaint_id"),
                            rs.getString("event_time"),
                            rs.getString("old_status"),
                            rs.getString("new_status"),
                            rs.getString("note"),
                            rs.getString("actor_user_id")
                    ));
                }
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return events;
    }

    public AppSettings loadSettings() throws SQLException {
        AppSettings defaults = new AppSettings();
        String python = getSetting(AppSettings.KEY_PYTHON_PATH).orElse(defaults.getPythonExecutable());
        double threshold = defaults.getSimilarityThreshold();
        int timeout = defaults.getAnalysisTimeoutSeconds();

        Optional<String> tOpt = getSetting(AppSettings.KEY_SIMILARITY_THRESHOLD);
        if (tOpt.isPresent()) {
            try { threshold = Double.parseDouble(tOpt.get()); } catch (NumberFormatException ignored) {}
        }
        Optional<String> toOpt = getSetting(AppSettings.KEY_TIMEOUT_SECONDS);
        if (toOpt.isPresent()) {
            try { timeout = Integer.parseInt(toOpt.get()); } catch (NumberFormatException ignored) {}
        }
        return new AppSettings(python, threshold, timeout);
    }

    public void saveSettings(AppSettings settings) throws SQLException {
        upsertSetting(AppSettings.KEY_PYTHON_PATH, settings.getPythonExecutable());
        upsertSetting(AppSettings.KEY_SIMILARITY_THRESHOLD, String.format(java.util.Locale.US, "%.2f", settings.getSimilarityThreshold()));
        upsertSetting(AppSettings.KEY_TIMEOUT_SECONDS, String.valueOf(settings.getAnalysisTimeoutSeconds()));
    }

    private Optional<String> getSetting(String key) throws SQLException {
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement("SELECT setting_value FROM app_settings WHERE setting_key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty();
            }
        } finally {
            dbManager.closeSafely(conn);
        }
    }

    private void upsertSetting(String key, String value) throws SQLException {
        Connection conn = dbManager.openConnection();
        try {
            boolean exists;
            try (PreparedStatement check = conn.prepareStatement("SELECT 1 FROM app_settings WHERE setting_key = ?")) {
                check.setString(1, key);
                try (ResultSet rs = check.executeQuery()) {
                    exists = rs.next();
                }
            }
            String sql = exists
                    ? "UPDATE app_settings SET setting_value = ? WHERE setting_key = ?"
                    : "INSERT INTO app_settings (setting_value, setting_key) VALUES (?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, value);
                ps.setString(2, key);
                ps.executeUpdate();
            }
        } finally {
            dbManager.closeSafely(conn);
        }
    }

    private void insertHistoryInternal(Connection conn, String complaintId, String eventTime,
                                       String oldStatus, String newStatus, String note, String actorUserId) throws SQLException {
        String sql = "INSERT INTO resolution_history (complaint_id, event_time, old_status, new_status, note, actor_user_id) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, complaintId);
            ps.setString(2, eventTime);
            ps.setString(3, oldStatus);
            ps.setString(4, newStatus);
            ps.setString(5, note);
            ps.setString(6, blankToNull(actorUserId));
            ps.executeUpdate();
        }
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private Complaint mapComplaint(ResultSet rs) throws SQLException {
        Complaint c = new Complaint();
        c.setId(rs.getString("id"));
        c.setTitle(rs.getString("title"));
        c.setDescription(rs.getString("description"));
        c.setBuilding(rs.getString("building"));
        c.setFloor(safeGetString(rs, "floor"));
        c.setRoomNumber(safeGetString(rs, "room_number"));
        c.setLocation(rs.getString("location"));
        c.setSubmittedAt(rs.getString("submitted_at"));
        c.setSubmittedByUserId(safeGetString(rs, "submitted_by_user_id"));
        c.setSubmittedByName(safeGetString(rs, "submitted_by_name"));
        c.setCategory(rs.getString("category"));
        c.setSuggestedPriority(rs.getString("suggested_priority"));
        c.setFinalPriority(rs.getString("final_priority"));
        c.setPriorityReason(rs.getString("priority_reason"));
        c.setPriorityReviewed(rs.getInt("priority_reviewed") == 1);
        c.setStatus(rs.getString("status"));
        c.setAssignedToUserId(safeGetString(rs, "assigned_to_user_id"));
        c.setAssignedToName(safeGetString(rs, "assigned_to_name"));
        c.setResolutionRemarks(safeGetString(rs, "resolution_remarks"));
        c.setDuplicateOfIds(rs.getString("duplicate_of_ids"));
        c.setMaxSimilarity(rs.getDouble("max_similarity"));
        c.setResolvedAt(rs.getString("resolved_at"));
        c.setDemo(rs.getInt("is_demo") == 1);
        c.setUpdatedAt(rs.getString("updated_at"));
        return c;
    }

    private String safeGetString(ResultSet rs, String col) {
        try {
            String val = rs.getString(col);
            return val == null ? "" : val;
        } catch (SQLException ex) {
            return "";
        }
    }
}
