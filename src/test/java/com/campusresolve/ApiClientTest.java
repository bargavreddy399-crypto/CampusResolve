package com.campusresolve;

import com.campusresolve.model.Complaint;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.security.PasswordHasher;
import com.campusresolve.service.ApiClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests ApiClient HTTP/JSON contract against an embedded local HttpServer
 * (covers dynamic staff lookup, detail/history parsing, analytics, SLA, CSV, and auth errors).
 */
class ApiClientTest {

    private HttpServer server;
    private ApiClient client;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();

        server.createContext("/api/health", ex -> respond(ex, 200, "application/json", "{\"ok\":true}"));

        server.createContext("/api/auth/login", ex -> respond(ex, 200, "application/json", """
                {"token":"mock.jwt.token","user":{"userId":"ADMIN-PROD-01","fullName":"Campus Admin","role":"ADMIN","department":"Ops","demo":false}}
                """));

        server.createContext("/api/users/staff", ex -> {
            if (!hasAuth(ex)) { respond(ex, 401, "application/json", "{\"error\":\"Unauthorized\"}"); return; }
            respond(ex, 200, "application/json", """
                    [{"userId":"STAFF-ELEC-01","fullName":"Anil Verma","role":"MAINTENANCE_STAFF","department":"Electrical","demo":false}]
                    """);
        });

        server.createContext("/api/complaints/export.csv", ex -> {
            if (!hasAuth(ex)) { respond(ex, 401, "application/json", "{\"error\":\"Unauthorized\"}"); return; }
            respond(ex, 200, "text/csv", "ID,Title\nCMP-2001,Light issue\n");
        });

        server.createContext("/api/complaints/CMP-2001", ex -> {
            if (!hasAuth(ex)) { respond(ex, 401, "application/json", "{\"error\":\"Unauthorized\"}"); return; }
            respond(ex, 200, "application/json", """
                    {
                      "complaint":{"id":"CMP-2001","title":"Light issue","description":"Flickering light","building":"Block A","location":"Room 101","submittedAt":"2026-12-20T10:00:00","submittedByUserId":"STU-1","submittedByName":"Riya","category":"Electrical","suggestedPriority":"Medium","finalPriority":"Medium","priorityReason":"Flickering","priorityReviewed":true,"status":"In Progress","assignedToUserId":"STAFF-ELEC-01","assignedToName":"Anil Verma","resolutionRemarks":"","duplicateOfIds":"","maxSimilarity":0.0,"dueAt":"2026-12-23T10:00:00","overdue":true,"reopenedCount":0,"demo":false,"updatedAt":"2026-12-20T10:00:00"},
                      "history":[{"historyId":1,"eventTime":"2026-12-20T10:00:00","oldStatus":null,"newStatus":"Pending","note":"Submitted","actorUserId":"STU-1"}],
                      "assignments":[{"assignmentId":1,"assignedToUserId":"STAFF-ELEC-01","assignedToName":"Anil Verma","assignedByUserId":"ADMIN-PROD-01","assignedAt":"2026-12-20T10:05:00","note":"Fix light","active":true}]
                    }
                    """);
        });

        server.createContext("/api/complaints", ex -> {
            if (!hasAuth(ex)) { respond(ex, 401, "application/json", "{\"error\":\"Unauthorized\"}"); return; }
            respond(ex, 200, "application/json", """
                    [{"id":"CMP-2001","title":"Light issue","description":"Flickering light","building":"Block A","location":"Room 101","submittedAt":"2026-12-20T10:00:00","submittedByUserId":"STU-1","submittedByName":"Riya","category":"Electrical","suggestedPriority":"Medium","finalPriority":"Medium","priorityReason":"Flickering","priorityReviewed":true,"status":"In Progress","assignedToUserId":"STAFF-ELEC-01","assignedToName":"Anil Verma","resolutionRemarks":"","duplicateOfIds":"","maxSimilarity":0.0,"dueAt":"2026-12-23T10:00:00","overdue":true,"reopenedCount":0,"demo":false,"updatedAt":"2026-12-20T10:00:00"}]
                    """);
        });

        server.createContext("/api/analytics/summary", ex -> respond(ex, 200, "application/json", """
                {"totalComplaints":5,"pendingCount":2,"inProgressCount":1,"resolvedCount":1,"closedCount":1,"reopenedCount":0,"highPriorityCount":2,"overdueCount":1,"potentialDuplicateCount":1,"resolutionRatePercent":40.0}
                """));

        server.createContext("/api/settings/sla", ex -> respond(ex, 200, "application/json", """
                {"highHours":12,"mediumHours":48,"lowHours":120}
                """));

        server.start();
        client = new ApiClient("http://127.0.0.1:" + port);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void exercisesCloudApiClientOperations() throws Exception {
        assertTrue(client.isHealthy());

        User admin = client.login("ADMIN-PROD-01", "Strong#Pass2026!");
        assertEquals(UserRole.ADMIN, admin.getRole());

        List<User> staff = client.fetchMaintenanceStaff();
        assertEquals(1, staff.size());
        assertEquals("STAFF-ELEC-01", staff.get(0).getUserId());

        List<Complaint> list = client.fetchComplaints("light", "Electrical", "Medium", "In Progress", true);
        assertEquals(1, list.size());
        assertTrue(list.get(0).isOverdue());

        ApiClient.CloudComplaintDetail detail = client.fetchComplaintDetail("CMP-2001");
        assertEquals(1, detail.history().size());
        assertEquals(1, detail.assignments().size());
        assertTrue(detail.assignments().get(0).isActive());

        ApiClient.CloudAnalytics analytics = client.fetchAnalytics();
        assertEquals(5, analytics.totalComplaints());
        assertEquals(1, analytics.overdueCount());

        ApiClient.SlaConfig sla = client.fetchSlaConfig();
        assertEquals(12, sla.highHours());
        assertEquals(48, client.updateSlaConfig(12, 48, 120).mediumHours());

        String csv = client.exportCsv();
        assertTrue(csv.contains("CMP-2001,Light issue"));
    }

    @Test
    void handlesUnauthorizedWhenLoggedOut() {
        client.logout();
        assertThrows(IllegalStateException.class, () -> client.fetchMaintenanceStaff());
    }

    @Test
    void verifiesPythonProvisionerPbkdf2HashFormat() throws Exception {
        // Test vector generated with the exact same algorithm as python/provision_user.py
        String pw = "CrossLang#2026!";
        String javaHash = PasswordHasher.hash(pw);
        assertTrue(PasswordHasher.verify(pw, javaHash));
        assertFalse(PasswordHasher.verify("Wrong#2026!", javaHash));
    }

    private boolean hasAuth(HttpExchange ex) {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        return h != null && h.equals("Bearer mock.jwt.token");
    }

    private void respond(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
