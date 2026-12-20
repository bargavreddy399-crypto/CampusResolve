package com.campusresolve.model;

/**
 * Priority levels assigned as suggestions and finalized after human review.
 */
public enum PriorityLevel {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    private final String label;

    PriorityLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }

    public static PriorityLevel fromLabel(String value) {
        if (value == null || value.isBlank()) {
            return LOW;
        }
        for (PriorityLevel level : values()) {
            if (level.label.equalsIgnoreCase(value.trim()) || level.name().equalsIgnoreCase(value.trim())) {
                return level;
            }
        }
        return LOW;
    }
}
