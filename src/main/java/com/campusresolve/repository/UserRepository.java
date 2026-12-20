package com.campusresolve.repository;

import com.campusresolve.db.DatabaseManager;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JDBC repository for user accounts, authentication lookup, and maintenance staff lists.
 */
public class UserRepository {

    private final DatabaseManager dbManager;

    public UserRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public Optional<User> findById(String userId) throws SQLException {
        if (userId == null || userId.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM users WHERE LOWER(user_id) = LOWER(?)";
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapUser(rs)) : Optional.empty();
            }
        } finally {
            dbManager.closeSafely(conn);
        }
    }

    public List<User> findByRole(UserRole role) throws SQLException {
        String sql = "SELECT * FROM users WHERE role = ? ORDER BY full_name ASC";
        List<User> list = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, role.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapUser(rs));
                }
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return list;
    }

    public List<User> findAll() throws SQLException {
        String sql = "SELECT * FROM users ORDER BY role ASC, user_id ASC";
        List<User> list = new ArrayList<>();
        Connection conn = dbManager.openConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapUser(rs));
            }
        } finally {
            dbManager.closeSafely(conn);
        }
        return list;
    }

    private User mapUser(ResultSet rs) throws SQLException {
        return new User(
                rs.getString("user_id"),
                rs.getString("full_name"),
                UserRole.fromStored(rs.getString("role")),
                rs.getString("department"),
                rs.getString("password_hash"),
                rs.getInt("is_demo") == 1,
                rs.getString("created_at")
        );
    }
}
