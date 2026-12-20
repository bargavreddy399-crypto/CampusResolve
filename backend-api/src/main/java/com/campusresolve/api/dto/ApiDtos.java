package com.campusresolve.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public final class ApiDtos {

    private ApiDtos() {}

    public record LoginRequest(@NotBlank String userId, @NotBlank String password) {}

    public record RegisterStudentRequest(
            @NotBlank @Size(min = 4, max = 32) String userId,
            @NotBlank @Size(min = 2, max = 100) String fullName,
            @NotBlank @Size(min = 2, max = 100) String department,
            @NotBlank @Size(min = 8, max = 100) String password
    ) {}

    public record UserDto(String userId, String fullName, String role, String department, boolean demo) {}

    public record AuthResponse(String token, UserDto user) {}

    public record CreateComplaintRequest(
            @NotBlank @Size(min = 4, max = 200) String title,
            @NotBlank @Size(min = 10, max = 4000) String description,
            @NotBlank @Size(max = 128) String building,
            @Size(max = 64) String floor,
            @Size(max = 64) String roomNumber
    ) {}

    public record ReviewComplaintRequest(
            @NotBlank String category,
            @NotBlank String finalPriority,
            boolean priorityReviewed,
            @Size(max = 1000) String note
    ) {}

    public record AssignStaffRequest(
            @NotBlank String staffUserId,
            @Size(max = 1000) String note
    ) {}

    public record UpdateStatusRequest(
            @NotBlank String status,
            @Size(max = 2000) String resolutionRemarks
    ) {}

    public record ReopenRequest(
            @NotBlank @Size(min = 5, max = 1000) String reason
    ) {}

    public record SlaConfigDto(
            @Min(1) @Max(720) int highHours,
            @Min(1) @Max(1440) int mediumHours,
            @Min(1) @Max(2160) int lowHours
    ) {}

    public record AttachmentDto(
            String attachmentId,
            String complaintId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String storageProvider,
            String uploadedByUserId,
            String uploadedAt
    ) {}

    public record HistoryDto(
            Long historyId,
            String eventTime,
            String oldStatus,
            String newStatus,
            String note,
            String actorUserId
    ) {}

    public record AssignmentDto(
            Long assignmentId,
            String assignedToUserId,
            String assignedToName,
            String assignedByUserId,
            String assignedAt,
            String note,
            boolean active
    ) {}

    public record ComplaintDto(
            String id,
            String title,
            String description,
            String building,
            String floor,
            String roomNumber,
            String location,
            String submittedAt,
            String submittedByUserId,
            String submittedByName,
            String category,
            String suggestedPriority,
            String finalPriority,
            String priorityReason,
            boolean priorityReviewed,
            String status,
            String assignedToUserId,
            String assignedToName,
            String resolutionRemarks,
            String duplicateOfIds,
            double maxSimilarity,
            String dueAt,
            boolean overdue,
            String resolvedAt,
            String confirmedAt,
            int reopenedCount,
            boolean demo,
            String updatedAt,
            List<AttachmentDto> attachments
    ) {}

    public record ComplaintDetailDto(
            ComplaintDto complaint,
            List<HistoryDto> history,
            List<AssignmentDto> assignments
    ) {}

    public record AnalyticsDto(
            int totalComplaints,
            int pendingCount,
            int inProgressCount,
            int resolvedCount,
            int closedCount,
            int reopenedCount,
            int highPriorityCount,
            int overdueCount,
            int potentialDuplicateCount,
            double resolutionRatePercent,
            Map<String, Integer> categoryDistribution
    ) {}

    public record StorageStatusDto(boolean enabled, String provider, long maxBytes) {}
}
