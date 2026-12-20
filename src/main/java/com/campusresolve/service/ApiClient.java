package com.campusresolve.service;

import com.campusresolve.model.Complaint;
import com.campusresolve.model.MaintenanceAssignment;
import com.campusresolve.model.ResolutionEvent;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-featured HTTP client connecting the Java Swing desktop application to the
 * deployed Spring Boot REST API (Render + Neon PostgreSQL) or local Docker API.
 * Uses generous timeouts to tolerate Render free-tier cold starts cleanly.
 * Never logs passwords or bearer JWT tokens.
 */
public class ApiClient {

    public static final String DEFAULT_CLOUD_API_URL = "https://campusresolve-7s25.onrender.com";
    public static final String DEFAULT_LOCAL_API_URL = "http://localhost:8080";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(65);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();
    private final String baseUrl;
    private String jwtToken;

    public record CloudComplaintDetail(
            Complaint complaint,
            List<ResolutionEvent> history,
            List<MaintenanceAssignment> assignments
    ) {}

    public record CloudAnalytics(
            int totalComplaints,
            int pendingCount,
            int inProgressCount,
            int resolvedCount,
            int closedCount,
            int reopenedCount,
            int highPriorityCount,
            int overdueCount,
            int potentialDuplicateCount,
            double resolutionRatePercent
    ) {}

    public record SlaConfig(int highHours, int mediumHours, int lowHours) {}

    public ApiClient(String baseUrl) {
        this.baseUrl = (baseUrl == null || baseUrl.isBlank())
                ? DEFAULT_CLOUD_API_URL
                : baseUrl.trim().replaceAll("/+$", "");
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public boolean isHealthy() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/health"))
                    .timeout(REQUEST_TIMEOUT)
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
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalArgumentException(extractError(resp.body(), "Authentication failed (HTTP " + resp.statusCode() + ")."));
        }
        JsonNode root = MAPPER.readTree(resp.body());
        this.jwtToken = root.path("token").asText();
        return mapUser(root.path("user"));
    }

    public List<Complaint> fetchComplaints() throws IOException, InterruptedException {
        return fetchComplaints("", "All", "All", "All", false);
    }

    public List<Complaint> fetchComplaints(String query, String category, String priority,
                                           String status, boolean overdueOnly) throws IOException, InterruptedException {
        String qs = "?q=" + enc(query)
                + "&category=" + enc(category)
                + "&priority=" + enc(priority)
                + "&status=" + enc(status)
                + "&overdueOnly=" + overdueOnly;
        HttpResponse<String> resp = httpClient.send(authGet("/api/complaints" + qs), HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to load complaints from API");
        JsonNode arr = MAPPER.readTree(resp.body());
        List<Complaint> list = new ArrayList<>();
        for (JsonNode n : arr) {
            list.add(mapComplaint(n));
        }
        return list;
    }

    public CloudComplaintDetail fetchComplaintDetail(String complaintId) throws IOException, InterruptedException {
        HttpResponse<String> resp = httpClient.send(authGet("/api/complaints/" + enc(complaintId)), HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to load complaint details");
        JsonNode root = MAPPER.readTree(resp.body());
        Complaint complaint = mapComplaint(root.path("complaint"));

        List<ResolutionEvent> history = new ArrayList<>();
        for (JsonNode h : root.path("history")) {
            history.add(new ResolutionEvent(
                    h.path("historyId").asLong(),
                    complaint.getId(),
                    h.path("eventTime").asText(""),
                    h.path("oldStatus").isNull() ? null : h.path("oldStatus").asText(null),
                    h.path("newStatus").asText(""),
                    h.path("note").asText(""),
                    h.path("actorUserId").isNull() ? null : h.path("actorUserId").asText(null)
            ));
        }

        List<MaintenanceAssignment> assignments = new ArrayList<>();
        for (JsonNode a : root.path("assignments")) {
            assignments.add(new MaintenanceAssignment(
                    a.path("assignmentId").asLong(),
                    complaint.getId(),
                    a.path("assignedToUserId").asText(""),
                    a.path("assignedToName").asText(""),
                    a.path("assignedByUserId").asText(""),
                    a.path("assignedAt").asText(""),
                    a.path("note").asText(""),
                    a.path("active").asBoolean(false)
            ));
        }
        return new CloudComplaintDetail(complaint, history, assignments);
    }

    public List<User> fetchMaintenanceStaff() throws IOException, InterruptedException {
        HttpResponse<String> resp = httpClient.send(authGet("/api/users/staff"), HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to load maintenance staff list");
        JsonNode arr = MAPPER.readTree(resp.body());
        List<User> list = new ArrayList<>();
        for (JsonNode n : arr) {
            list.add(mapUser(n));
        }
        return list;
    }

    public CloudAnalytics fetchAnalytics() throws IOException, InterruptedException {
        HttpResponse<String> resp = httpClient.send(authGet("/api/analytics/summary"), HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to load cloud analytics");
        JsonNode n = MAPPER.readTree(resp.body());
        return new CloudAnalytics(
                n.path("totalComplaints").asInt(),
                n.path("pendingCount").asInt(),
                n.path("inProgressCount").asInt(),
                n.path("resolvedCount").asInt(),
                n.path("closedCount").asInt(),
                n.path("reopenedCount").asInt(),
                n.path("highPriorityCount").asInt(),
                n.path("overdueCount").asInt(),
                n.path("potentialDuplicateCount").asInt(),
                n.path("resolutionRatePercent").asDouble()
        );
    }

    public SlaConfig fetchSlaConfig() throws IOException, InterruptedException {
        HttpResponse<String> resp = httpClient.send(authGet("/api/settings/sla"), HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to load SLA config");
        JsonNode n = MAPPER.readTree(resp.body());
        return new SlaConfig(n.path("highHours").asInt(24), n.path("mediumHours").asInt(72), n.path("lowHours").asInt(168));
    }

    public SlaConfig updateSlaConfig(int highHours, int mediumHours, int lowHours) throws IOException, InterruptedException {
        String body = MAPPER.writeValueAsString(Map.of(
                "highHours", highHours,
                "mediumHours", mediumHours,
                "lowHours", lowHours
        ));
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/settings/sla"))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + jwtToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        ensureOk(resp, "Failed to update SLA config");
        JsonNode n = MAPPER.readTree(resp.body());
        return new SlaConfig(n.path("highHours").asInt(24), n.path("mediumHours").asInt(72), n.path("lowHours").asInt(168));
    }

    public String exportCsv() throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/complaints/export.csv"))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + jwtToken)
                .header("Accept", "text/csv")
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        ensureOk(resp, "CSV export failed");
        return resp.body();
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
        HttpResponse<String> resp = authPost("/api/complaints/" + enc(complaintId) + "/confirm", Map.of());
        ensureOk(resp, "Confirm resolution failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint reopenComplaint(String complaintId, String reason) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + enc(complaintId) + "/reopen", Map.of("reason", reason));
        ensureOk(resp, "Reopen failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint updateStatus(String complaintId, String status, String remarks) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + enc(complaintId) + "/status",
                Map.of("status", status, "resolutionRemarks", remarks == null ? "" : remarks));
        ensureOk(resp, "Status update failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint assignStaff(String complaintId, String staffUserId, String note) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + enc(complaintId) + "/assign",
                Map.of("staffUserId", staffUserId, "note", note == null ? "" : note));
        ensureOk(resp, "Assignment failed");
        return mapComplaint(MAPPER.readTree(resp.body()));
    }

    public Complaint reviewComplaint(String complaintId, String category, String finalPriority,
                                     boolean reviewed, String note) throws IOException, InterruptedException {
        HttpResponse<String> resp = authPost("/api/complaints/" + enc(complaintId) + "/review", Map.of(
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
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + jwtToken)
                .header("Accept", "application/json")
                .GET()
                .build();
    }

    private HttpResponse<String> authPost(String path, Object bodyObj) throws IOException, InterruptedException {
        String body = MAPPER.writeValueAsString(bodyObj);
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + jwtToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private void ensureOk(HttpResponse<String> resp, String prefix) {
        if (resp.statusCode() == 401) {
            throw new IllegalStateException("Session expired or unauthorized (HTTP 401). Please sign in again.");
        }
        if (resp.statusCode() == 403) {
            throw new IllegalStateException(extractError(resp.body(), "Access denied (HTTP 403)."));
        }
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

    private String enc(String raw) {
        return URLEncoder.encode(raw == null ? "" : raw, StandardCharsets.UTF_8);
    }

    private User mapUser(JsonNode u) {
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
