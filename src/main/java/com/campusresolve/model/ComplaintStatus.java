package com.campusresolve.model;

/**
 * Supported complaint lifecycle statuses.
 */
public enum ComplaintStatus {
    PENDING("Pending"),
    IN_PROGRESS("In Progress"),
    RESOLVED("Resolved"),
    CLOSED("Closed"),
    REOPENED("Reopened");

    private final String label;

    ComplaintStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }

    public static ComplaintStatus fromLabel(String value) {
        if (value == null || value.isBlank()) {
            return PENDING;
        }
        for (ComplaintStatus status : values()) {
            if (status.label.equalsIgnoreCase(value.trim()) || status.name().equalsIgnoreCase(value.trim())) {
                return status;
            }
        }
        return PENDING;
    }
}
