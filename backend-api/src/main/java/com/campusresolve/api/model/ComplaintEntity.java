package com.campusresolve.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "complaints")
public class ComplaintEntity {

    @Id
    @Column(name = "id", length = 32)
    private String id;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "building", nullable = false, length = 128)
    private String building;

    @Column(name = "floor", nullable = false, length = 64)
    private String floor = "";

    @Column(name = "room_number", nullable = false, length = 64)
    private String roomNumber = "";

    @Column(name = "location", nullable = false, length = 128)
    private String location;

    @Column(name = "submitted_at", nullable = false, length = 40)
    private String submittedAt;

    @Column(name = "submitted_by_user_id", nullable = false, length = 32)
    private String submittedByUserId;

    @Column(name = "category", nullable = false, length = 64)
    private String category;

    @Column(name = "suggested_priority", nullable = false, length = 16)
    private String suggestedPriority;

    @Column(name = "final_priority", nullable = false, length = 16)
    private String finalPriority;

    @Column(name = "priority_reason", nullable = false, columnDefinition = "TEXT")
    private String priorityReason;

    @Column(name = "priority_reviewed", nullable = false)
    private boolean priorityReviewed;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "Pending";

    @Column(name = "assigned_to_user_id", length = 32)
    private String assignedToUserId;

    @Column(name = "resolution_remarks", nullable = false, columnDefinition = "TEXT")
    private String resolutionRemarks = "";

    @Column(name = "duplicate_of_ids", nullable = false, length = 512)
    private String duplicateOfIds = "";

    @Column(name = "max_similarity", nullable = false)
    private double maxSimilarity;

    @Column(name = "due_at", length = 40)
    private String dueAt;

    @Column(name = "resolved_at", length = 40)
    private String resolvedAt;

    @Column(name = "confirmed_at", length = 40)
    private String confirmedAt;

    @Column(name = "reopened_count", nullable = false)
    private int reopenedCount;

    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    @Column(name = "updated_at", nullable = false, length = 40)
    private String updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getBuilding() { return building; }
    public void setBuilding(String building) { this.building = building; }
    public String getFloor() { return floor; }
    public void setFloor(String floor) { this.floor = floor == null ? "" : floor; }
    public String getRoomNumber() { return roomNumber; }
    public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber == null ? "" : roomNumber; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(String submittedAt) { this.submittedAt = submittedAt; }
    public String getSubmittedByUserId() { return submittedByUserId; }
    public void setSubmittedByUserId(String submittedByUserId) { this.submittedByUserId = submittedByUserId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getSuggestedPriority() { return suggestedPriority; }
    public void setSuggestedPriority(String suggestedPriority) { this.suggestedPriority = suggestedPriority; }
    public String getFinalPriority() { return finalPriority; }
    public void setFinalPriority(String finalPriority) { this.finalPriority = finalPriority; }
    public String getPriorityReason() { return priorityReason; }
    public void setPriorityReason(String priorityReason) { this.priorityReason = priorityReason; }
    public boolean isPriorityReviewed() { return priorityReviewed; }
    public void setPriorityReviewed(boolean priorityReviewed) { this.priorityReviewed = priorityReviewed; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getAssignedToUserId() { return assignedToUserId; }
    public void setAssignedToUserId(String assignedToUserId) { this.assignedToUserId = assignedToUserId; }
    public String getResolutionRemarks() { return resolutionRemarks; }
    public void setResolutionRemarks(String resolutionRemarks) { this.resolutionRemarks = resolutionRemarks == null ? "" : resolutionRemarks; }
    public String getDuplicateOfIds() { return duplicateOfIds; }
    public void setDuplicateOfIds(String duplicateOfIds) { this.duplicateOfIds = duplicateOfIds == null ? "" : duplicateOfIds; }
    public double getMaxSimilarity() { return maxSimilarity; }
    public void setMaxSimilarity(double maxSimilarity) { this.maxSimilarity = maxSimilarity; }
    public String getDueAt() { return dueAt; }
    public void setDueAt(String dueAt) { this.dueAt = dueAt; }
    public String getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(String resolvedAt) { this.resolvedAt = resolvedAt; }
    public String getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(String confirmedAt) { this.confirmedAt = confirmedAt; }
    public int getReopenedCount() { return reopenedCount; }
    public void setReopenedCount(int reopenedCount) { this.reopenedCount = reopenedCount; }
    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
