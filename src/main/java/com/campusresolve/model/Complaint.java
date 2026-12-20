package com.campusresolve.model;

import java.util.List;

/**
 * Domain model representing a campus maintenance complaint.
 */
public class Complaint {

    public static final List<String> CATEGORIES = List.of(
            "Electrical",
            "Water and Plumbing",
            "Internet and Network",
            "Cleanliness",
            "Classroom Equipment",
            "Hostel Maintenance",
            "Safety",
            "Other"
    );

    public static final List<String> SAMPLE_BUILDINGS = List.of(
            "Engineering Block A",
            "Science Block B",
            "Central Library",
            "Computer Center",
            "Admin & Seminar Block",
            "Hostel Wing C",
            "Main Cafeteria",
            "Main Auditorium",
            "Sports Complex"
    );

    public static final List<String> SAMPLE_FLOORS = List.of(
            "Ground Floor",
            "1st Floor",
            "2nd Floor",
            "3rd Floor",
            "4th Floor",
            "Basement",
            "Outdoor / Courtyard"
    );

    private String id;
    private String title;
    private String description;
    private String building;
    private String floor;
    private String roomNumber;
    private String location;
    private String submittedAt;
    private String submittedByUserId;
    private String submittedByName;
    private String category;
    private String suggestedPriority;
    private String finalPriority;
    private String priorityReason;
    private boolean priorityReviewed;
    private String status;
    private String assignedToUserId;
    private String assignedToName;
    private String resolutionRemarks;
    private String duplicateOfIds;
    private double maxSimilarity;
    private String dueAt;
    private String resolvedAt;
    private String confirmedAt;
    private int reopenedCount;
    private boolean overdue;
    private boolean demo;
    private String updatedAt;

    public Complaint() {
        this.floor = "";
        this.roomNumber = "";
        this.category = "Other";
        this.suggestedPriority = PriorityLevel.LOW.getLabel();
        this.finalPriority = PriorityLevel.LOW.getLabel();
        this.priorityReason = "Not analyzed yet. Human review required.";
        this.status = ComplaintStatus.PENDING.getLabel();
        this.resolutionRemarks = "";
        this.duplicateOfIds = "";
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getBuilding() { return building; }
    public void setBuilding(String building) { this.building = building; }

    public String getFloor() { return floor == null ? "" : floor; }
    public void setFloor(String floor) { this.floor = floor == null ? "" : floor; }

    public String getRoomNumber() { return roomNumber == null ? "" : roomNumber; }
    public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber == null ? "" : roomNumber; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(String submittedAt) { this.submittedAt = submittedAt; }

    public String getSubmittedByUserId() { return submittedByUserId; }
    public void setSubmittedByUserId(String submittedByUserId) { this.submittedByUserId = submittedByUserId; }

    public String getSubmittedByName() { return submittedByName; }
    public void setSubmittedByName(String submittedByName) { this.submittedByName = submittedByName; }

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

    public String getAssignedToName() { return assignedToName; }
    public void setAssignedToName(String assignedToName) { this.assignedToName = assignedToName; }

    public String getResolutionRemarks() { return resolutionRemarks == null ? "" : resolutionRemarks; }
    public void setResolutionRemarks(String resolutionRemarks) { this.resolutionRemarks = resolutionRemarks == null ? "" : resolutionRemarks; }

    public String getDuplicateOfIds() { return duplicateOfIds == null ? "" : duplicateOfIds; }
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

    public boolean isOverdue() { return overdue; }
    public void setOverdue(boolean overdue) { this.overdue = overdue; }

    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public boolean hasPotentialDuplicates() {
        return duplicateOfIds != null && !duplicateOfIds.isBlank();
    }
}
