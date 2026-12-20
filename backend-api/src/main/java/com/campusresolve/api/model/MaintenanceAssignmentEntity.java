package com.campusresolve.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "maintenance_assignments")
public class MaintenanceAssignmentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "assignment_id")
    private Long assignmentId;

    @Column(name = "complaint_id", nullable = false, length = 32)
    private String complaintId;

    @Column(name = "assigned_to_user_id", nullable = false, length = 32)
    private String assignedToUserId;

    @Column(name = "assigned_by_user_id", nullable = false, length = 32)
    private String assignedByUserId;

    @Column(name = "assigned_at", nullable = false, length = 40)
    private String assignedAt;

    @Column(name = "note", nullable = false, columnDefinition = "TEXT")
    private String note = "";

    @Column(name = "active", nullable = false)
    private boolean active = true;

    public Long getAssignmentId() { return assignmentId; }
    public void setAssignmentId(Long assignmentId) { this.assignmentId = assignmentId; }
    public String getComplaintId() { return complaintId; }
    public void setComplaintId(String complaintId) { this.complaintId = complaintId; }
    public String getAssignedToUserId() { return assignedToUserId; }
    public void setAssignedToUserId(String assignedToUserId) { this.assignedToUserId = assignedToUserId; }
    public String getAssignedByUserId() { return assignedByUserId; }
    public void setAssignedByUserId(String assignedByUserId) { this.assignedByUserId = assignedByUserId; }
    public String getAssignedAt() { return assignedAt; }
    public void setAssignedAt(String assignedAt) { this.assignedAt = assignedAt; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note == null ? "" : note; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
