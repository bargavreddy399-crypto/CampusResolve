package com.campusresolve.model;

/**
 * Application user roles for role-based access control (RBAC).
 */
public enum UserRole {
    STUDENT_FACULTY("Student / Faculty"),
    ADMIN("Administrator"),
    MAINTENANCE_STAFF("Maintenance Staff");

    private final String label;

    UserRole(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }

    public static UserRole fromStored(String value) {
        if (value == null || value.isBlank()) {
            return STUDENT_FACULTY;
        }
        String normalized = value.trim();
        for (UserRole role : values()) {
            if (role.name().equalsIgnoreCase(normalized) || role.label.equalsIgnoreCase(normalized)) {
                return role;
            }
        }
        return STUDENT_FACULTY;
    }
}
