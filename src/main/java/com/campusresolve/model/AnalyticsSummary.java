package com.campusresolve.model;

import java.util.List;

/**
 * Real-time analytics snapshot computed directly from the database.
 */
public record AnalyticsSummary(
        int totalComplaints,
        int pendingCount,
        int inProgressCount,
        int resolvedCount,
        int highPriorityCount,
        int mediumPriorityCount,
        int lowPriorityCount,
        int potentialDuplicateCount,
        int reviewedPriorityCount,
        double resolutionRatePercent,
        Double averageResolutionHours,
        List<CategoryCount> categoryDistribution,
        List<RecurringIssue> recurringIssues
) {}
