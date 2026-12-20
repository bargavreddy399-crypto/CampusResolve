package com.campusresolve.service;

import com.campusresolve.model.Complaint;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP client connecting the Java Swing desktop application to the shared
 * CampusResolve Spring Boot REST API (PostgreSQL-backed multi-user mode).
 * The offline SQLite mode remains available as a zero-config fallback.
 */
public class ApiClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();
    private final String baseUrl;
    private String jwtToken;

    public ApiClient(String baseUrl) {
        this.baseUrl = baseUrl == null ? "http://localhost:8080" : baseUrl.trim().replaceAll("/+$", "");
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public boolean isHealthy() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/health"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() == 200;
        } catch (Exception ex) {
            return false;
        }
    }

    public User login(String userId, String password) throws IOException, InterruptedException {
        String body = MAPPER.writeValueAsString(Map.of("userId", userId, "password", password));
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/auth/login"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalArgumentException(extractError(resp.body(), "Authentication failed (HTTP " + resp.statusCode() + ")."));
        }
        JsonNode root = MAPPER.readTree(resp.body());
        this.jwtToken = root.path("token").asText();
        JsonNode u = root.path("user");
        return new User(
                u.path("userId").asText(),
                u.path("fullName").asText(),
                UserRole.fromStored(u.path("role").asText()),
                u.path("department").asText(""),
                "",
                u.path("demo").asBoolean(false),
                ""
        );
    }

    public List<Complaint> fetchComplaints() throws IOException, InterruptedException {
        HttpRequest req = authGet("/api/complaints");
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to load complaints from API");
        JsonNode arr = MAPPER.readTree(resp.body());
        List<Complaint> list = new ArrayList<>();
        for (JsonNode n : arr) {
            list.add(mapComplaint(n));
        }
        return list;
    }

    public Complaint createComplaint(String title, String description, String building,
                                     String floor, String roomNumber) throws IOException, InterruptedException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("description", description);
        payload.put("building", building);
        payload.put("floor", floor == null ? "" : floor);
        payload.put("roomNumber", roomNumber == null ? "" : roomNumber);
        HttpResponse<String> resp = authPost("/api/complaints", payload);
        if (resp.statusCode() != 201) {
            throw new IllegalStateException(extractError(resp.body(), "Create failed (HTTP " + resp.statusCode() + ")."));
        }
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint confirmResolution(String complaintId) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + complaintId + "/confirm", Map.of());
        ensureOk(resp, "Confirm resolution failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint reopenComplaint(String complaintId, String reason) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + complaintId + "/reopen", Map.of("reason", reason));
        ensureOk(resp, "Reopen failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint updateStatus(String complaintId, String status, String remarks) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + complaintId + "/status",
                Map.of("status", status, "resolutionRemarks", remarks == null ? "" : remarks));
        ensureOk(resp, "Status update failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint assignStaff(String complaintId, String staffUserId, String note) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + complaintId + "/assign",
                Map.of("staffUserId", staffUserId, "note", note == null ? "" : note));
        ensureOk(resp, "Assignment failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint reviewComplaint(String complaintId, String category, String finalPriority,
                                     boolean reviewed, String note) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + complaintId + "/review", Map.of(
                "category", category,
                "finalPriority", finalPriority,
                "priorityReviewed", reviewed,
                "note", note == null ? "" : note
        ));
        ensureOk(resp, "Review update failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public String getJwtToken() {
        return jwtToken;
    }

    public void logout() {
        this.jwtToken = null;
    }

    private HttpRequest authGet(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + jwtToken)
                .header("Accept", "application/json")
                .GET()
                .build();
    }

    private HttpResponse<String> authPost(String path, Object bodyObj) throws IOException, InterruptedException {
        String body = MAPPER.writeValueAsString(bodyObj);
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(25))
                .header("Authorization", "Bearer " + jwtToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private void ensureOk(HttpResponse<String> resp, String prefix) {
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException(extractError(resp.body(), prefix + " (HTTP " + resp.statusCode() + ")."));
        }
    }

    private String extractError(String body, String fallback) {
        try {
            JsonNode n = MAPPER.readTree(body);
            if (n.has("error")) return n.get("error").asText();
        } catch (Exception ignored) {}
        return fallback;
    }

    private Complaint mapComplaint(JsonNode n) {
        Complaint c = new Complaint();
        c.setId(n.path("id").asText());
        c.setTitle(n.path("title").asText());
        c.setDescription(n.path("description").asText());
        c.setBuilding(n.path("building").asText());
        c.setFloor(n.path("floor").asText(""));
        c.setRoomNumber(n.path("roomNumber").asText(""));
        c.setLocation(n.path("location").asText());
        c.setSubmittedAt(n.path("submittedAt").asText());
        c.setSubmittedByUserId(n.path("submittedByUserId").asText(""));
        c.setSubmittedByName(n.path("submittedByName").asText(""));
        c.setCategory(n.path("category").asText("Other"));
        c.setSuggestedPriority(n.path("suggestedPriority").asText("Low"));
        c.setFinalPriority(n.path("finalPriority").asText("Low"));
        c.setPriorityReason(n.path("priorityReason").asText(""));
        c.setPriorityReviewed(n.path("priorityReviewed").asBoolean(false));
        c.setStatus(n.path("status").asText("Pending"));
        c.setAssignedToUserId(n.path("assignedToUserId").isNull() ? "" : n.path("assignedToUserId").asText(""));
        c.setAssignedToName(n.path("assignedToName").asText(""));
        c.setResolutionRemarks(n.path("resolutionRemarks").asText(""));
        c.setDuplicateOfIds(n.path("duplicateOfIds").asText(""));
        c.setMaxSimilarity(n.path("maxSimilarity").asDouble(0.0));
        c.setDueAt(n.path("dueAt").isNull() ? null : n.path("dueAt").asText(null));
        c.setResolvedAt(n.path("resolvedAt").isNull() ? null : n.path("resolvedAt").asText(null));
        c.setConfirmedAt(n.path("confirmedAt").isNull() ? null : n.path("confirmedAt").asText(null));
        c.setReopenedCount(n.path("reopenedCount").asInt(0));
        c.setOverdue(n.path("overdue").asBoolean(false));
        c.setDemo(n.path("demo").asBoolean(false));
        c.setUpdatedAt(n.path("updatedAt").asText(""));
        return c;
    }
}
