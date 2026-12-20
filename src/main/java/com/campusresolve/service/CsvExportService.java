package com.campusresolve.service;

import com.campusresolve.model.Complaint;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Exports complaint records to RFC-4180 compliant CSV files.
 */
public class CsvExportService {

    private static final String HEADER = String.join(",",
            "ID",
            "Title",
            "Description",
            "Building",
            "Floor",
            "Room Number",
            "Location",
            "Submitted At",
            "Submitted By",
            "Category",
            "Suggested Priority",
            "Final Priority",
            "Priority Reviewed",
            "Priority Reason",
            "Status",
            "Assigned To",
            "Resolution Remarks",
            "Potential Duplicate IDs",
            "Max Similarity",
            "Resolved At",
            "Synthetic Demo"
    );

    public int exportToCsv(List<Complaint> complaints, Path outputPath) throws IOException {
        if (outputPath.getParent() != null && !Files.exists(outputPath.getParent())) {
            Files.createDirectories(outputPath.getParent());
        }

        int count = 0;
        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write(HEADER);
            writer.newLine();
            for (Complaint c : complaints) {
                writer.write(String.join(",",
                        escape(c.getId()),
                        escape(c.getTitle()),
                        escape(c.getDescription()),
                        escape(c.getBuilding()),
                        escape(c.getFloor()),
                        escape(c.getRoomNumber()),
                        escape(c.getLocation()),
                        escape(c.getSubmittedAt()),
                        escape(formatPerson(c.getSubmittedByUserId(), c.getSubmittedByName())),
                        escape(c.getCategory()),
                        escape(c.getSuggestedPriority()),
                        escape(c.getFinalPriority()),
                        escape(c.isPriorityReviewed() ? "Yes" : "No"),
                        escape(c.getPriorityReason()),
                        escape(c.getStatus()),
                        escape(formatPerson(c.getAssignedToUserId(), c.getAssignedToName())),
                        escape(c.getResolutionRemarks()),
                        escape(c.getDuplicateOfIds()),
                        escape(String.format(java.util.Locale.US, "%.2f", c.getMaxSimilarity())),
                        escape(c.getResolvedAt() == null ? "" : c.getResolvedAt()),
                        escape(c.isDemo() ? "Yes" : "No")
                ));
                writer.newLine();
                count++;
            }
        }
        return count;
    }

    private static String formatPerson(String id, String name) {
        if (id == null || id.isBlank()) return "";
        if (name == null || name.isBlank()) return id;
        return name + " (" + id + ")";
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        String sanitized = value;
        // Neutralize spreadsheet formula injection when opened in Excel
        if (!sanitized.isEmpty()) {
            char first = sanitized.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                sanitized = "'" + sanitized;
            }
        }
        if (sanitized.contains(",") || sanitized.contains("\"") || sanitized.contains("\n") || sanitized.contains("\r")) {
            return "\"" + sanitized.replace("\"", "\"\"") + "\"";
        }
        return sanitized;
    }
}
