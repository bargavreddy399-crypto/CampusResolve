package com.campusresolve.model;

/**
 * Tracks assignment of a complaint to a maintenance employee.
 */
public class MaintenanceAssignment {

    private long assignmentId;
    private String complaintId;
    private String assignedToUserId;
    private String assignedToName;
    private String assignedByUserId;
    private String assignedAt;
    private String note;
    private boolean active;

    public MaintenanceAssignment() {}

    public MaintenanceAssignment(long assignmentId, String complaintId, String assignedToUserId,
                                 String assignedToName, String assignedByUserId,
                                 String assignedAt, String note, boolean active) {
        this.assignmentId = assignmentId;
        this.complaintId = complaintId;
        this.assignedToUserId = assignedToUserId;
        this.assignedToName = assignedToName;
        this.assignedByUserId = assignedByUserId;
        this.assignedAt = assignedAt;
        this.note = note;
        this.active = active;
    }

    public long getAssignmentId() { return assignmentId; }
    public void setAssignmentId(long assignmentId) { this.assignmentId = assignmentId; }

    public String getComplaintId() { return complaintId; }
    public void setComplaintId(String complaintId) { this.complaintId = complaintId; }

    public String getAssignedToUserId() { return assignedToUserId; }
    public void setAssignedToUserId(String assignedToUserId) { this.assignedToUserId = assignedToUserId; }

    public String getAssignedToName() { return assignedToName; }
    public void setAssignedToName(String assignedToName) { this.assignedToName = assignedToName; }

    public String getAssignedByUserId() { return assignedByUserId; }
    public void setAssignedByUserId(String assignedByUserId) { this.assignedByUserId = assignedByUserId; }

    public String getAssignedAt() { return assignedAt; }
    public void setAssignedAt(String assignedAt) { this.assignedAt = assignedAt; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
