package com.campusresolve.model;

/**
 * Authenticated or registered user account (Student/Faculty, Administrator, or Maintenance Staff).
 */
public class User {

    private String userId;
    private String fullName;
    private UserRole role;
    private String department;
    private String passwordHash;
    private boolean demo;
    private String createdAt;

    public User() {}

    public User(String userId, String fullName, UserRole role, String department,
                String passwordHash, boolean demo, String createdAt) {
        this.userId = userId;
        this.fullName = fullName;
        this.role = role;
        this.department = department;
        this.passwordHash = passwordHash;
        this.demo = demo;
        this.createdAt = createdAt;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public UserRole getRole() { return role; }
    public void setRole(UserRole role) { this.role = role; }

    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String displayLabel() {
        return fullName + " (" + userId + " · " + department + ")";
    }

    @Override
    public String toString() {
        return displayLabel();
    }
}
