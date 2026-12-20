package com.campusresolve.model;

/**
 * Recurring maintenance hotspot grouped by building and category.
 */
public record RecurringIssue(String building, String category, int count, int unresolvedCount) {}
