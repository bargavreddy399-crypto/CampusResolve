package com.campusresolve.api;

import com.campusresolve.api.model.ComplaintEntity;
import com.campusresolve.api.repo.ComplaintJpaRepository;
import com.campusresolve.api.security.AuthRateLimitFilter;
import com.campusresolve.api.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CampusResolveApiIntegrationTest {

    private static final byte[] MINIMAL_VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private ComplaintJpaRepository complaintRepo;

    private String login(String userId, String password) throws Exception {
        String body = mapper.writeValueAsString(java.util.Map.of("userId", userId, "password", password));
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", not(emptyString())))
                .andReturn();
        return mapper.readTree(res.getResponse().getContentAsString()).path("token").asText();
    }

    @Test
    void healthAndAuthSecurityEnforced() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok", is(true)));

        // Unauthenticated requests rejected with 401
        mockMvc.perform(get("/api/complaints"))
                .andExpect(status().isUnauthorized());

        // Tampered JWT rejected with 401
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer invalid.tampered.token"))
                .andExpect(status().isUnauthorized());

        // Wrong password rejected with 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"STU-1001\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void completeMultiUserLifecycleWithConfirmReopenOverdueAndRbac() throws Exception {
        String studentToken = login("STU-1001", "Student@123");
        String facultyToken = login("FAC-2001", "Faculty@123");
        String adminToken = login("ADMIN-01", "Admin@123");
        String staff1Token = login("STAFF-01", "Staff@123");
        String staff2Token = login("STAFF-02", "Staff@123");

        // 1. Student submits complaint (auto-analyzed by Python + duplicate check)
        String submitPayload = """
                {
                  "title": "Water pipe burst flooding Science Block corridor",
                  "description": "Heavy water pipe leak outside ground floor restroom flooding the corridor and making the floor slippery.",
                  "building": "Science Block B",
                  "floor": "Ground Floor",
                  "roomNumber": "Corridor"
                }
                """;
        MvcResult createdRes = mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.submittedByUserId", is("STU-1001")))
                .andExpect(jsonPath("$.status", is("Pending")))
                .andExpect(jsonPath("$.priorityReviewed", is(false)))
                .andExpect(jsonPath("$.dueAt", not(emptyString())))
                .andReturn();

        JsonNode created = mapper.readTree(createdRes.getResponse().getContentAsString());
        String cid = created.path("id").asText();
        assertEquals("Water and Plumbing", created.path("category").asText());
        assertEquals("High", created.path("suggestedPriority").asText());
        assertTrue(created.path("duplicateOfIds").asText().contains("CMP-1003"),
                "Expected duplicate detection to flag CMP-1003");

        // 2. IDOR / RBAC checks
        mockMvc.perform(get("/api/complaints/" + cid)
                        .header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/complaints/" + cid + "/assign")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffUserId\":\"STAFF-01\",\"note\":\"Self assign\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/complaints/export.csv")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/complaints/" + cid)
                        .header("Authorization", "Bearer " + staff1Token))
                .andExpect(status().isForbidden());

        // 3. Admin reviews priority & assigns STAFF-02
        mockMvc.perform(post("/api/complaints/" + cid + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Water and Plumbing\",\"finalPriority\":\"High\",\"priorityReviewed\":true,\"note\":\"Confirmed urgent leak.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priorityReviewed", is(true)));

        mockMvc.perform(post("/api/complaints/" + cid + "/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffUserId\":\"STAFF-02\",\"note\":\"Dispatch plumbing crew.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedToUserId", is("STAFF-02")));

        // STAFF-01 still cannot access STAFF-02's assigned complaint
        mockMvc.perform(get("/api/complaints/" + cid)
                        .header("Authorization", "Bearer " + staff1Token))
                .andExpect(status().isForbidden());

        // 4. STAFF-02 updates status: Pending -> In Progress -> Resolved (remarks required)
        mockMvc.perform(post("/api/complaints/" + cid + "/status")
                        .header("Authorization", "Bearer " + staff2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"In Progress\",\"resolutionRemarks\":\"Shut off main valve.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("In Progress")));

        mockMvc.perform(post("/api/complaints/" + cid + "/status")
                        .header("Authorization", "Bearer " + staff2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"Resolved\",\"resolutionRemarks\":\"ok\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/complaints/" + cid + "/status")
                        .header("Authorization", "Bearer " + staff2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"Resolved\",\"resolutionRemarks\":\"Replaced burst pipe section and dried corridor.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("Resolved")))
                .andExpect(jsonPath("$.resolvedAt", not(emptyString())));

        // 5. Faculty cannot confirm or reopen student's complaint
        mockMvc.perform(post("/api/complaints/" + cid + "/confirm")
                        .header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isForbidden());

        // 6. Student reopens resolved complaint with reason
        mockMvc.perform(post("/api/complaints/" + cid + "/reopen")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Water started dripping slowly again near the joint.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("Reopened")))
                .andExpect(jsonPath("$.reopenedCount", is(1)));

        // 7. Staff re-resolves & Student confirms resolution -> Closed
        mockMvc.perform(post("/api/complaints/" + cid + "/status")
                        .header("Authorization", "Bearer " + staff2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"Resolved\",\"resolutionRemarks\":\"Tightened flange and sealed joint permanently.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("Resolved")));

        mockMvc.perform(post("/api/complaints/" + cid + "/confirm")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("Closed")))
                .andExpect(jsonPath("$.confirmedAt", not(emptyString())));

        // 8. Admin exports CSV containing updated record
        MvcResult csvRes = mockMvc.perform(get("/api/complaints/export.csv")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(csvRes.getResponse().getContentAsString().contains(cid));
        assertTrue(csvRes.getResponse().getContentAsString().contains("Closed"));
    }

    @Test
    void detectsOverdueComplaintsAndUpdatesSlaConfig() throws Exception {
        String adminToken = login("ADMIN-01", "Admin@123");

        // Force CMP-1007 due_at into the past so overdue detection is deterministic
        ComplaintEntity c = complaintRepo.findById("CMP-1007").orElseThrow();
        c.setStatus("Pending");
        c.setDueAt(LocalDateTime.now().minusHours(5).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")));
        complaintRepo.save(c);

        mockMvc.perform(get("/api/complaints?overdueOnly=true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem("CMP-1007")));

        // Admin updates configurable SLA deadlines
        mockMvc.perform(put("/api/settings/sla")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"highHours\":12,\"mediumHours\":48,\"lowHours\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highHours", is(12)))
                .andExpect(jsonPath("$.mediumHours", is(48)));
    }

    @Test
    void validatesOptionalPhotoUploadsAndAuthorizesDownloads() throws Exception {
        String studentToken = login("STU-1001", "Student@123");
        String facultyToken = login("FAC-2001", "Faculty@123");

        // Reject spoofed file claiming to be .jpg without JPEG magic bytes
        MockMultipartFile fakeJpg = new MockMultipartFile(
                "file", "malware.jpg", "image/jpeg", "not really an image".getBytes()
        );
        mockMvc.perform(multipart("/api/complaints/CMP-1001/photos")
                        .file(fakeJpg)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isBadRequest());

        // Accept valid PNG image for student's own complaint (CMP-1001 owned by STU-1001)
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "evidence.png", "image/png", MINIMAL_VALID_PNG
        );
        MvcResult uploadRes = mockMvc.perform(multipart("/api/complaints/CMP-1001/photos")
                        .file(validPng)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType", is("image/png")))
                .andReturn();
        String attachmentId = mapper.readTree(uploadRes.getResponse().getContentAsString()).path("attachmentId").asText();

        // Owner can download with X-Content-Type-Options: nosniff
        mockMvc.perform(get("/api/complaints/CMP-1001/photos/" + attachmentId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType("image/png"));

        // Different student/faculty cannot download (403 Forbidden)
        mockMvc.perform(get("/api/complaints/CMP-1001/photos/" + attachmentId)
                        .header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentSelfRegistrationAlwaysAssignsStudentFacultyRole() throws Exception {
        String regPayload = """
                {
                  "userId": "STU-9009",
                  "fullName": "Neha Rao",
                  "department": "Electrical Engineering",
                  "password": "StrongPassword!123",
                  "role": "ADMIN"
                }
                """;
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.userId", is("STU-9009")))
                .andExpect(jsonPath("$.user.role", is("STUDENT_FACULTY")));

        // Known demo password must be rejected during self-registration
        String weakPayload = """
                {
                  "userId": "STU-9010",
                  "fullName": "Test Weak",
                  "department": "Math",
                  "password": "Student@123"
                }
                """;
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(weakPayload))
                .andExpect(status().isBadRequest());
    }

    @Test
    void enforcesProductionJwtSecretExpiryAndAuthRateLimit() throws Exception {
        // 1. Production mode must fail fast without strong secret
        assertThrows(IllegalStateException.class, () -> new JwtService("", 60, true));
        assertThrows(IllegalStateException.class, () -> new JwtService("short-secret", 60, true));
        assertThrows(IllegalStateException.class, () -> new JwtService("local-docker-dev-change-me-1234567890", 60, true));

        // 2. Expired JWT token must be rejected
        String strongSecret = "prod-audit-test-jwt-secret-key-at-least-40-bytes-long";
        JwtService jwt = new JwtService(strongSecret, 60, true);
        String expired = Jwts.builder()
                .subject("STU-1001")
                .claim("role", "STUDENT_FACULTY")
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(strongSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
        assertTrue(jwt.parseToken(expired).isEmpty(), "Expired JWT must be rejected");

        // 3. Rate limiter blocks bursts with HTTP 429 + Retry-After
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 2);
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.5");
            MockHttpServletResponse resp = new MockHttpServletResponse();
            filter.doFilter(req, resp, new MockFilterChain());
            assertEquals(200, resp.getStatus());
        }
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse blockedResp = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedResp, new MockFilterChain());
        assertEquals(429, blockedResp.getStatus());
        assertEquals("60", blockedResp.getHeader("Retry-After"));
    }
}
