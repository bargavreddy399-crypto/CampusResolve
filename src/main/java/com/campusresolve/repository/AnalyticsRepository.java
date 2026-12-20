package com.campusresolve.repository;

import com.campusresolve.model.AnalyticsSummary;
import com.campusresolve.model.CategoryCount;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.ComplaintStatus;
import com.campusresolve.model.PriorityLevel;
import com.campusresolve.model.RecurringIssue;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Computes real-time analytics directly from stored database complaints (no hardcoded numbers).
 */
public class AnalyticsRepository {

    private final ComplaintRepository complaintRepository;

    public AnalyticsRepository(ComplaintRepository complaintRepository) {
        this.complaintRepository = complaintRepository;
    }

    public AnalyticsSummary computeSummary() throws SQLException {
        List<Complaint> all = complaintRepository.findAll();

        int total = all.size();
        int pending = 0;
        int inProgress = 0;
        int resolved = 0;
        int high = 0;
        int medium = 0;
        int low = 0;
        int duplicates = 0;
        int reviewed = 0;

        double totalResolutionHours = 0.0;
        int resolvedWithTimestamp = 0;

        Map<String, Integer> categoryCounts = new LinkedHashMap<>();
        for (String cat : Complaint.CATEGORIES) {
            categoryCounts.put(cat, 0);
        }

        Map<String, int[]> recurringMap = new LinkedHashMap<>();

        for (Complaint c : all) {
            String status = c.getStatus();
            if (ComplaintStatus.PENDING.getLabel().equalsIgnoreCase(status)) {
                pending++;
            } else if (ComplaintStatus.IN_PROGRESS.getLabel().equalsIgnoreCase(status)) {
                inProgress++;
            } else if (ComplaintStatus.RESOLVED.getLabel().equalsIgnoreCase(status)) {
                resolved++;
                Double hours = computeResolutionHours(c.getSubmittedAt(), c.getResolvedAt());
                if (hours != null && hours >= 0) {
                    totalResolutionHours += hours;
                    resolvedWithTimestamp++;
                }
            }

            String prio = c.getFinalPriority();
            if (PriorityLevel.HIGH.getLabel().equalsIgnoreCase(prio)) {
                high++;
            } else if (PriorityLevel.MEDIUM.getLabel().equalsIgnoreCase(prio)) {
                medium++;
            } else {
                low++;
            }

            if (c.hasPotentialDuplicates()) {
                duplicates++;
            }
            if (c.isPriorityReviewed()) {
                reviewed++;
            }

            String cat = c.getCategory() == null ? "Other" : c.getCategory();
            categoryCounts.merge(cat, 1, Integer::sum);

            String key = c.getBuilding() + "||" + cat;
            int[] counts = recurringMap.computeIfAbsent(key, k -> new int[]{0, 0});
            counts[0]++;
            if (!ComplaintStatus.RESOLVED.getLabel().equalsIgnoreCase(status)) {
                counts[1]++;
            }
        }

        double resolutionRate = total == 0 ? 0.0 : (resolved * 100.0) / total;
        Double avgResolutionHours = resolvedWithTimestamp == 0 ? null : totalResolutionHours / resolvedWithTimestamp;

        List<CategoryCount> catDistribution = categoryCounts.entrySet().stream()
                .map(e -> new CategoryCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingInt(CategoryCount::count).reversed())
                .collect(Collectors.toList());

        List<RecurringIssue> recurring = recurringMap.entrySet().stream()
                .map(e -> {
                    String[] parts = e.getKey().split("\\|\\|", 2);
                    return new RecurringIssue(parts[0], parts.length > 1 ? parts[1] : "Other", e.getValue()[0], e.getValue()[1]);
                })
                .filter(r -> r.count() >= 1)
                .sorted(Comparator.comparingInt(RecurringIssue::count).reversed()
                        .thenComparing(Comparator.comparingInt(RecurringIssue::unresolvedCount).reversed()))
                .limit(10)
                .collect(Collectors.toList());

        return new AnalyticsSummary(
                total,
                pending,
                inProgress,
                resolved,
                high,
                medium,
                low,
                duplicates,
                reviewed,
                resolutionRate,
                avgResolutionHours,
                catDistribution,
                recurring
        );
    }

    private Double computeResolutionHours(String submittedAt, String resolvedAt) {
        if (submittedAt == null || submittedAt.isBlank() || resolvedAt == null || resolvedAt.isBlank()) {
            return null;
        }
        try {
            LocalDateTime start = LocalDateTime.parse(submittedAt);
            LocalDateTime end = LocalDateTime.parse(resolvedAt);
            return Duration.between(start, end).toMinutes() / 60.0;
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
