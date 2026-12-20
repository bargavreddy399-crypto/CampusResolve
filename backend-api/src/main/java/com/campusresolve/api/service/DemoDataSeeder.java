package com.campusresolve.api.service;

import com.campusresolve.api.model.*;
import com.campusresolve.api.repo.*;
import com.campusresolve.api.security.PasswordHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Seeds clearly labeled synthetic demo users and complaints on an empty database
 * when campusresolve.seed.demo-data=true (default for dev & interviews).
 */
@Component
public class DemoDataSeeder implements CommandLineRunner {

    private final boolean enabled;
    private final Environment environment;
    private final UserJpaRepository userRepo;
    private final ComplaintJpaRepository complaintRepo;
    private final MaintenanceAssignmentJpaRepository assignmentRepo;
    private final ResolutionEventJpaRepository historyRepo;
    private final SlaService slaService;
    private final ObjectMapper mapper = new ObjectMapper();

    public DemoDataSeeder(
            @Value("${campusresolve.seed.demo-data:true}") boolean enabled,
            Environment environment,
            UserJpaRepository userRepo,
            ComplaintJpaRepository complaintRepo,
            MaintenanceAssignmentJpaRepository assignmentRepo,
            ResolutionEventJpaRepository historyRepo,
            SlaService slaService
    ) {
        this.enabled = enabled;
        this.environment = environment;
        this.userRepo = userRepo;
        this.complaintRepo = complaintRepo;
        this.assignmentRepo = assignmentRepo;
        this.historyRepo = historyRepo;
        this.slaService = slaService;
    }

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        // Hard block: NEVER seed synthetic demo accounts or complaints when prod profile is active.
        if (!enabled || environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        seedUsers();
        if (complaintRepo.count() == 0) {
            seedComplaints();
        }
    }

    private void seedUsers() {
        String now = LocalDateTime.now().format(SlaService.ISO_FMT);
        Object[][] users = {
                {"STU-1001", "Aarav Sharma", UserRole.STUDENT_FACULTY, "Computer Science", "Student@123"},
                {"FAC-2001", "Dr. Meera Nair", UserRole.STUDENT_FACULTY, "Physics Dept.", "Faculty@123"},
                {"ADMIN-01", "Priya Verma", UserRole.ADMIN, "Campus Administration", "Admin@123"},
                {"STAFF-01", "Ramesh Kumar", UserRole.MAINTENANCE_STAFF, "Electrical & Classroom", "Staff@123"},
                {"STAFF-02", "Sunil Yadav", UserRole.MAINTENANCE_STAFF, "Plumbing & Cleanliness", "Staff@123"},
                {"STAFF-03", "Kiran Patel", UserRole.MAINTENANCE_STAFF, "Network & Safety", "Staff@123"},
        };
        for (Object[] u : users) {
            String id = (String) u[0];
            if (userRepo.existsById(id)) continue;
            UserEntity entity = new UserEntity();
            entity.setUserId(id);
            entity.setFullName((String) u[1]);
            entity.setRole((UserRole) u[2]);
            entity.setDepartment((String) u[3]);
            entity.setPasswordHash(PasswordHasher.hash((String) u[4]));
            entity.setDemo(true);
            entity.setCreatedAt(now);
            userRepo.save(entity);
        }
    }

    private void seedComplaints() throws Exception {
        Path file = null;
        for (Path p : List.of(Path.of("../data/synthetic_complaints.json"), Path.of("data/synthetic_complaints.json"))) {
            if (Files.exists(p)) {
                file = p;
                break;
            }
        }
        if (file == null) return;

        JsonNode root = mapper.readTree(Files.readString(file, StandardCharsets.UTF_8));
        int idx = 0;
        for (JsonNode n : root.path("complaints")) {
            String id = n.path("id").asText();
            String submitter = (idx % 3 == 1) ? "FAC-2001" : "STU-1001";
            String prio = n.path("final_priority").asText("Low");
            String submitted = n.path("submitted_at").asText();
            String status = n.path("status").asText("Pending");

            ComplaintEntity c = new ComplaintEntity();
            c.setId(id);
            c.setTitle(n.path("title").asText());
            c.setDescription(n.path("description").asText());
            c.setBuilding(n.path("building").asText());
            c.setLocation(n.path("location").asText());
            c.setSubmittedAt(submitted);
            c.setSubmittedByUserId(submitter);
            c.setCategory(n.path("category").asText("Other"));
            c.setSuggestedPriority(n.path("suggested_priority").asText("Low"));
            c.setFinalPriority(prio);
            c.setPriorityReason(n.path("priority_reason").asText(""));
            c.setPriorityReviewed(n.path("priority_reviewed").asBoolean(false));
            c.setStatus(status);
            c.setDueAt(slaService.computeDueAt(submitted, prio));
            c.setResolvedAt(n.path("resolved_at").isNull() ? null : n.path("resolved_at").asText(null));
            c.setDuplicateOfIds("CMP-1004".equals(id) ? "CMP-1003" : ("CMP-1006".equals(id) ? "CMP-1005" : ""));
            c.setMaxSimilarity("CMP-1004".equals(id) ? 0.52 : ("CMP-1006".equals(id) ? 0.62 : 0.0));
            c.setDemo(true);
            c.setUpdatedAt(c.getResolvedAt() != null ? c.getResolvedAt() : submitted);

            if ("CMP-1001".equals(id) || "CMP-1002".equals(id) || "CMP-1008".equals(id) || "CMP-1009".equals(id)) {
                c.setAssignedToUserId("STAFF-01");
            } else if ("CMP-1003".equals(id) || "CMP-1015".equals(id)) {
                c.setAssignedToUserId("STAFF-02");
            } else if ("CMP-1005".equals(id) || "CMP-1010".equals(id) || "CMP-1014".equals(id)) {
                c.setAssignedToUserId("STAFF-03");
            }
            if ("Resolved".equals(status)) {
                c.setResolutionRemarks("Issue repaired and verified (synthetic demo remark).");
            }

            complaintRepo.save(c);
            ResolutionEventEntity ev = new ResolutionEventEntity();
            ev.setComplaintId(id);
            ev.setEventTime(submitted);
            ev.setNewStatus("Pending");
            ev.setNote("Synthetic demo complaint submitted by " + submitter + ".");
            ev.setActorUserId(submitter);
            historyRepo.save(ev);

            if (c.getAssignedToUserId() != null) {
                MaintenanceAssignmentEntity a = new MaintenanceAssignmentEntity();
                a.setComplaintId(id);
                a.setAssignedToUserId(c.getAssignedToUserId());
                a.setAssignedByUserId("ADMIN-01");
                a.setAssignedAt(submitted);
                a.setNote("Initial synthetic demo assignment.");
                a.setActive(true);
                assignmentRepo.save(a);
            }
            idx++;
        }
    }
}
