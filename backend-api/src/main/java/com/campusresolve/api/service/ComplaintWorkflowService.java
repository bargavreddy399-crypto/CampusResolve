package com.campusresolve.api.service;

import com.campusresolve.api.dto.ApiDtos.*;
import com.campusresolve.api.model.*;
import com.campusresolve.api.repo.*;
import com.campusresolve.api.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ComplaintWorkflowService {

    public static final List<String> CATEGORIES = List.of(
            "Electrical", "Water and Plumbing", "Internet and Network", "Cleanliness",
            "Classroom Equipment", "Hostel Maintenance", "Safety", "Other"
    );

    private final ComplaintJpaRepository complaintRepo;
    private final UserJpaRepository userRepo;
    private final MaintenanceAssignmentJpaRepository assignmentRepo;
    private final ResolutionEventJpaRepository historyRepo;
    private final ComplaintAttachmentJpaRepository attachmentRepo;
    private final PythonAnalysisBridge pythonBridge;
    private final SlaService slaService;

    public ComplaintWorkflowService(
            ComplaintJpaRepository complaintRepo,
            UserJpaRepository userRepo,
            MaintenanceAssignmentJpaRepository assignmentRepo,
            ResolutionEventJpaRepository historyRepo,
            ComplaintAttachmentJpaRepository attachmentRepo,
            PythonAnalysisBridge pythonBridge,
            SlaService slaService
    ) {
        this.complaintRepo = complaintRepo;
        this.userRepo = userRepo;
        this.assignmentRepo = assignmentRepo;
        this.historyRepo = historyRepo;
        this.attachmentRepo = attachmentRepo;
        this.pythonBridge = pythonBridge;
        this.slaService = slaService;
    }

    @Transactional
    public ComplaintDto createComplaint(UserPrincipal actor, CreateComplaintRequest req) {
        if (actor.role() == UserRole.MAINTENANCE_STAFF) {
            throw new AccessDeniedException("Maintenance staff cannot submit student/faculty complaints.");
        }
        String now = nowIso();
        String floor = req.floor() == null ? "" : req.floor().trim();
        String room = req.roomNumber() == null ? "" : req.roomNumber().trim();
        String location = composeLocation(floor, room);

        List<ComplaintEntity> existing = complaintRepo.findAllByOrderBySubmittedAtDescIdDesc();
        PythonAnalysisBridge.AnalysisSummary analysis = pythonBridge.analyze(
                req.title().trim(), req.description().trim(), req.building().trim(), location, existing
        );

        ComplaintEntity entity = new ComplaintEntity();
        entity.setId(nextId(existing));
        entity.setTitle(req.title().trim());
        entity.setDescription(req.description().trim());
        entity.setBuilding(req.building().trim());
        entity.setFloor(floor);
        entity.setRoomNumber(room);
        entity.setLocation(location);
        entity.setSubmittedAt(now);
        entity.setSubmittedByUserId(actor.userId());
        entity.setCategory(CATEGORIES.contains(analysis.category()) ? analysis.category() : "Other");
        entity.setSuggestedPriority(validPriority(analysis.suggestedPriority()));
        entity.setFinalPriority(entity.getSuggestedPriority());
        entity.setPriorityReason(analysis.priorityReason());
        entity.setPriorityReviewed(false);
        entity.setStatus("Pending");
        entity.setDuplicateOfIds(analysis.duplicateIds());
        entity.setMaxSimilarity(analysis.maxSimilarity());
        entity.setDueAt(slaService.computeDueAt(now, entity.getFinalPriority()));
        entity.setReopenedCount(0);
        entity.setDemo(false);
        entity.setUpdatedAt(now);

        complaintRepo.save(entity);
        recordHistory(entity.getId(), null, "Pending",
                "Submitted by " + actor.userId() + ". Python analysis (" + analysis.engine() + "): "
                        + entity.getCategory() + " / " + entity.getSuggestedPriority() + " (pending admin review).",
                actor.userId());
        return toDto(entity, buildUserNameMap());
    }

    public List<ComplaintDto> listVisible(UserPrincipal actor, String query, String category,
                                          String priority, String status, boolean overdueOnly) {
        List<ComplaintEntity> base = switch (actor.role()) {
            case ADMIN -> complaintRepo.findAllByOrderBySubmittedAtDescIdDesc();
            case STUDENT_FACULTY -> complaintRepo.findBySubmittedByUserIdOrderBySubmittedAtDescIdDesc(actor.userId());
            case MAINTENANCE_STAFF -> complaintRepo.findByAssignedToUserIdOrderBySubmittedAtDescIdDesc(actor.userId());
        };
        Map<String, String> names = buildUserNameMap();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        return base.stream()
                .filter(c -> q.isEmpty()
                        || c.getId().toLowerCase(Locale.ROOT).contains(q)
                        || c.getTitle().toLowerCase(Locale.ROOT).contains(q)
                        || c.getDescription().toLowerCase(Locale.ROOT).contains(q)
                        || c.getBuilding().toLowerCase(Locale.ROOT).contains(q)
                        || c.getLocation().toLowerCase(Locale.ROOT).contains(q)
                        || c.getSubmittedByUserId().toLowerCase(Locale.ROOT).contains(q))
                .filter(c -> isBlankOrAll(category) || c.getCategory().equalsIgnoreCase(category))
                .filter(c -> isBlankOrAll(priority) || c.getFinalPriority().equalsIgnoreCase(priority))
                .filter(c -> isBlankOrAll(status) || c.getStatus().equalsIgnoreCase(status))
                .filter(c -> !overdueOnly || slaService.isOverdue(c))
                .map(c -> toDto(c, names))
                .toList();
    }

    public ComplaintDetailDto getDetail(UserPrincipal actor, String complaintId) {
        ComplaintEntity c = requireReadable(actor, complaintId);
        Map<String, String> names = buildUserNameMap();
        List<HistoryDto> history = historyRepo.findByComplaintIdOrderByHistoryIdDesc(complaintId).stream()
                .map(h -> new HistoryDto(h.getHistoryId(), h.getEventTime(), h.getOldStatus(), h.getNewStatus(), h.getNote(), h.getActorUserId()))
                .toList();
        List<AssignmentDto> assignments = assignmentRepo.findByComplaintIdOrderByAssignmentIdDesc(complaintId).stream()
                .map(a -> new AssignmentDto(a.getAssignmentId(), a.getAssignedToUserId(),
                        names.getOrDefault(a.getAssignedToUserId(), a.getAssignedToUserId()),
                        a.getAssignedByUserId(), a.getAssignedAt(), a.getNote(), a.isActive()))
                .toList();
        return new ComplaintDetailDto(toDto(c, names), history, assignments);
    }

    @Transactional
    public ComplaintDto reviewComplaint(UserPrincipal actor, String complaintId, ReviewComplaintRequest req) {
        requireRole(actor, UserRole.ADMIN, "Only Administrators can review complaints and finalize priority.");
        ComplaintEntity c = findOrThrow(complaintId);
        String prio = validPriority(req.finalPriority());
        if (!CATEGORIES.contains(req.category())) {
            throw new IllegalArgumentException("Invalid category: " + req.category());
        }
        c.setCategory(req.category());
        c.setFinalPriority(prio);
        c.setPriorityReviewed(req.priorityReviewed());
        c.setDueAt(slaService.computeDueAt(c.getSubmittedAt(), prio));
        c.setUpdatedAt(nowIso());
        complaintRepo.save(c);

        String note = (req.note() == null || req.note().isBlank())
                ? "Admin reviewed: category=" + c.getCategory() + ", final priority=" + prio + " (reviewed=" + req.priorityReviewed() + ")."
                : req.note().trim();
        recordHistory(c.getId(), c.getStatus(), c.getStatus(), note, actor.userId());
        return toDto(c, buildUserNameMap());
    }

    @Transactional
    public ComplaintDto assignStaff(UserPrincipal actor, String complaintId, AssignStaffRequest req) {
        requireRole(actor, UserRole.ADMIN, "Only Administrators can assign maintenance staff.");
        ComplaintEntity c = findOrThrow(complaintId);
        UserEntity staff = userRepo.findByUserIdIgnoreCase(req.staffUserId().trim())
                .orElseThrow(() -> new IllegalArgumentException("Maintenance staff user not found: " + req.staffUserId()));
        if (staff.getRole() != UserRole.MAINTENANCE_STAFF) {
            throw new IllegalArgumentException("Target user is not Maintenance Staff: " + staff.getUserId());
        }

        String now = nowIso();
        for (MaintenanceAssignmentEntity prev : assignmentRepo.findByComplaintIdOrderByAssignmentIdDesc(complaintId)) {
            if (prev.isActive()) {
                prev.setActive(false);
                assignmentRepo.save(prev);
            }
        }
        MaintenanceAssignmentEntity assignment = new MaintenanceAssignmentEntity();
        assignment.setComplaintId(complaintId);
        assignment.setAssignedToUserId(staff.getUserId());
        assignment.setAssignedByUserId(actor.userId());
        assignment.setAssignedAt(now);
        String note = (req.note() == null || req.note().isBlank()) ? "Assigned for maintenance inspection." : req.note().trim();
        assignment.setNote(note);
        assignment.setActive(true);
        assignmentRepo.save(assignment);

        c.setAssignedToUserId(staff.getUserId());
        c.setUpdatedAt(now);
        complaintRepo.save(c);
        recordHistory(complaintId, c.getStatus(), c.getStatus(),
                "Assigned to " + staff.getFullName() + " (" + staff.getUserId() + "): " + note, actor.userId());
        return toDto(c, buildUserNameMap());
    }

    @Transactional
    public ComplaintDto updateStatus(UserPrincipal actor, String complaintId, UpdateStatusRequest req) {
        if (actor.role() == UserRole.STUDENT_FACULTY) {
            throw new AccessDeniedException("Students and faculty cannot update maintenance status directly.");
        }
        ComplaintEntity c = findOrThrow(complaintId);
        if (actor.role() == UserRole.MAINTENANCE_STAFF
                && !actor.userId().equalsIgnoreCase(c.getAssignedToUserId())) {
            throw new AccessDeniedException("You can only update complaints assigned to you.");
        }

        String oldStatus = c.getStatus();
        String nextStatus = normalizeStatus(req.status());
        if (actor.role() == UserRole.MAINTENANCE_STAFF && !isValidStaffTransition(oldStatus, nextStatus)) {
            throw new IllegalArgumentException("Invalid status transition: " + oldStatus + " -> " + nextStatus);
        }
        if ("Closed".equals(nextStatus) && actor.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only the submitting student (confirmation) or Admin can mark a complaint Closed.");
        }

        String remarks = req.resolutionRemarks() == null ? "" : req.resolutionRemarks().trim();
        if ("Resolved".equals(nextStatus) && remarks.length() < 5) {
            throw new IllegalArgumentException("Resolution remarks (at least 5 characters) are required when marking Resolved.");
        }

        String now = nowIso();
        c.setStatus(nextStatus);
        if (!remarks.isEmpty()) {
            c.setResolutionRemarks(remarks);
        }
        if ("Resolved".equals(nextStatus)) {
            c.setResolvedAt(now);
        } else if ("Pending".equals(nextStatus) || "In Progress".equals(nextStatus) || "Reopened".equals(nextStatus)) {
            c.setResolvedAt(null);
            c.setConfirmedAt(null);
        }
        c.setUpdatedAt(now);
        complaintRepo.save(c);

        String note = remarks.isEmpty()
                ? actor.fullName() + " changed status from " + oldStatus + " to " + nextStatus + "."
                : actor.fullName() + " updated status to " + nextStatus + ": " + remarks;
        recordHistory(complaintId, oldStatus, nextStatus, note, actor.userId());
        return toDto(c, buildUserNameMap());
    }

    @Transactional
    public ComplaintDto confirmResolution(UserPrincipal actor, String complaintId) {
        ComplaintEntity c = findOrThrow(complaintId);
        if (actor.role() != UserRole.STUDENT_FACULTY || !actor.userId().equalsIgnoreCase(c.getSubmittedByUserId())) {
            throw new AccessDeniedException("Only the submitting student/faculty can confirm resolution.");
        }
        if (!"Resolved".equals(c.getStatus())) {
            throw new IllegalArgumentException("Only Resolved complaints can be confirmed as Closed (current: " + c.getStatus() + ").");
        }
        String now = nowIso();
        c.setStatus("Closed");
        c.setConfirmedAt(now);
        c.setUpdatedAt(now);
        complaintRepo.save(c);
        recordHistory(complaintId, "Resolved", "Closed",
                "Student/Faculty confirmed resolution and closed the complaint.", actor.userId());
        return toDto(c, buildUserNameMap());
    }

    @Transactional
    public ComplaintDto reopenComplaint(UserPrincipal actor, String complaintId, ReopenRequest req) {
        ComplaintEntity c = findOrThrow(complaintId);
        if (actor.role() != UserRole.STUDENT_FACULTY || !actor.userId().equalsIgnoreCase(c.getSubmittedByUserId())) {
            throw new AccessDeniedException("Only the submitting student/faculty can reopen this complaint.");
        }
        if (!"Resolved".equals(c.getStatus()) && !"Closed".equals(c.getStatus())) {
            throw new IllegalArgumentException("Only Resolved or Closed complaints can be reopened (current: " + c.getStatus() + ").");
        }
        String oldStatus = c.getStatus();
        String now = nowIso();
        c.setStatus("Reopened");
        c.setReopenedCount(c.getReopenedCount() + 1);
        c.setResolvedAt(null);
        c.setConfirmedAt(null);
        c.setDueAt(slaService.computeDueAt(now, c.getFinalPriority()));
        c.setUpdatedAt(now);
        complaintRepo.save(c);
        recordHistory(complaintId, oldStatus, "Reopened",
                "Reopened by " + actor.userId() + ": " + req.reason().trim(), actor.userId());
        return toDto(c, buildUserNameMap());
    }

    public ComplaintEntity requireReadable(UserPrincipal actor, String complaintId) {
        ComplaintEntity c = findOrThrow(complaintId);
        boolean allowed = switch (actor.role()) {
            case ADMIN -> true;
            case STUDENT_FACULTY -> actor.userId().equalsIgnoreCase(c.getSubmittedByUserId());
            case MAINTENANCE_STAFF -> actor.userId().equalsIgnoreCase(c.getAssignedToUserId());
        };
        if (!allowed) {
            throw new AccessDeniedException("You do not have permission to access complaint " + complaintId + ".");
        }
        return c;
    }

    public AnalyticsDto computeAnalytics(UserPrincipal actor) {
        requireRole(actor, UserRole.ADMIN, "Analytics are restricted to Administrators.");
        List<ComplaintEntity> all = complaintRepo.findAll();
        int total = all.size();
        int pending = 0, inProg = 0, resolved = 0, closed = 0, reopened = 0, high = 0, overdue = 0, dups = 0;
        Map<String, Integer> catDist = new LinkedHashMap<>();
        for (String cat : CATEGORIES) catDist.put(cat, 0);

        for (ComplaintEntity c : all) {
            switch (c.getStatus()) {
                case "Pending" -> pending++;
                case "In Progress" -> inProg++;
                case "Resolved" -> resolved++;
                case "Closed" -> closed++;
                case "Reopened" -> reopened++;
                default -> pending++;
            }
            if ("High".equalsIgnoreCase(c.getFinalPriority())) high++;
            if (slaService.isOverdue(c)) overdue++;
            if (c.getDuplicateOfIds() != null && !c.getDuplicateOfIds().isBlank()) dups++;
            catDist.merge(c.getCategory(), 1, Integer::sum);
        }
        double rate = total == 0 ? 0.0 : ((resolved + closed) * 100.0) / total;
        return new AnalyticsDto(total, pending, inProg, resolved, closed, reopened, high, overdue, dups,
                Math.round(rate * 10.0) / 10.0, catDist);
    }

    public String exportCsv(UserPrincipal actor) {
        requireRole(actor, UserRole.ADMIN, "CSV export is restricted to Administrators.");
        List<ComplaintDto> rows = listVisible(actor, "", "All", "All", "All", false);
        StringBuilder sb = new StringBuilder();
        sb.append("ID,Title,Building,Floor,Room,Submitted By,Category,Final Priority,Reviewed,Status,Overdue,Due At,Assigned To,Reopened Count,Resolution Remarks,Resolved At,Confirmed At\n");
        for (ComplaintDto c : rows) {
            sb.append(String.join(",",
                    csv(c.id()), csv(c.title()), csv(c.building()), csv(c.floor()), csv(c.roomNumber()),
                    csv(c.submittedByUserId()), csv(c.category()), csv(c.finalPriority()),
                    c.priorityReviewed() ? "Yes" : "No",
                    csv(c.status()), c.overdue() ? "Yes" : "No", csv(c.dueAt()),
                    csv(c.assignedToUserId()), String.valueOf(c.reopenedCount()),
                    csv(c.resolutionRemarks()), csv(c.resolvedAt()), csv(c.confirmedAt())
            )).append('\n');
        }
        return sb.toString();
    }

    private ComplaintEntity findOrThrow(String complaintId) {
        return complaintRepo.findById(complaintId)
                .orElseThrow(() -> new NoSuchElementException("Complaint not found: " + complaintId));
    }

    private void requireRole(UserPrincipal actor, UserRole required, String msg) {
        if (actor.role() != required) {
            throw new AccessDeniedException(msg);
        }
    }

    private void recordHistory(String complaintId, String oldStatus, String newStatus, String note, String actorId) {
        ResolutionEventEntity ev = new ResolutionEventEntity();
        ev.setComplaintId(complaintId);
        ev.setEventTime(nowIso());
        ev.setOldStatus(oldStatus);
        ev.setNewStatus(newStatus);
        ev.setNote(note);
        ev.setActorUserId(actorId);
        historyRepo.save(ev);
    }

    private Map<String, String> buildUserNameMap() {
        return userRepo.findAll().stream()
                .collect(Collectors.toMap(UserEntity::getUserId, UserEntity::getFullName, (a, b) -> a));
    }

    public ComplaintDto toDto(ComplaintEntity c, Map<String, String> names) {
        List<AttachmentDto> attachments = attachmentRepo.findByComplaintIdOrderByUploadedAtDesc(c.getId()).stream()
                .map(a -> new AttachmentDto(a.getAttachmentId(), a.getComplaintId(), a.getOriginalFilename(),
                        a.getContentType(), a.getSizeBytes(), a.getStorageProvider(), a.getUploadedByUserId(), a.getUploadedAt()))
                .toList();
        return new ComplaintDto(
                c.getId(), c.getTitle(), c.getDescription(), c.getBuilding(), c.getFloor(), c.getRoomNumber(),
                c.getLocation(), c.getSubmittedAt(), c.getSubmittedByUserId(),
                names.getOrDefault(c.getSubmittedByUserId(), c.getSubmittedByUserId()),
                c.getCategory(), c.getSuggestedPriority(), c.getFinalPriority(), c.getPriorityReason(),
                c.isPriorityReviewed(), c.getStatus(), c.getAssignedToUserId(),
                c.getAssignedToUserId() == null ? "" : names.getOrDefault(c.getAssignedToUserId(), c.getAssignedToUserId()),
                c.getResolutionRemarks(), c.getDuplicateOfIds(), c.getMaxSimilarity(),
                c.getDueAt(), slaService.isOverdue(c), c.getResolvedAt(), c.getConfirmedAt(),
                c.getReopenedCount(), c.isDemo(), c.getUpdatedAt(), attachments
        );
    }

    private boolean isValidStaffTransition(String current, String next) {
        if (current.equalsIgnoreCase(next)) return true;
        if ("Pending".equalsIgnoreCase(current) || "Reopened".equalsIgnoreCase(current)) {
            return "In Progress".equalsIgnoreCase(next) || "Resolved".equalsIgnoreCase(next);
        }
        if ("In Progress".equalsIgnoreCase(current)) {
            return "Resolved".equalsIgnoreCase(next);
        }
        return false;
    }

    private String normalizeStatus(String raw) {
        if (raw == null) return "Pending";
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "in progress", "in_progress" -> "In Progress";
            case "resolved" -> "Resolved";
            case "closed" -> "Closed";
            case "reopened" -> "Reopened";
            default -> "Pending";
        };
    }

    private String validPriority(String raw) {
        if ("High".equalsIgnoreCase(raw)) return "High";
        if ("Medium".equalsIgnoreCase(raw)) return "Medium";
        return "Low";
    }

    private String composeLocation(String floor, String room) {
        if (floor.isEmpty() && room.isEmpty()) return "Unspecified";
        if (floor.isEmpty()) return room;
        if (room.isEmpty()) return floor;
        return floor + " — " + room;
    }

    private String nextId(List<ComplaintEntity> existing) {
        int max = 1000;
        for (ComplaintEntity c : existing) {
            if (c.getId() != null && c.getId().startsWith("CMP-")) {
                try { max = Math.max(max, Integer.parseInt(c.getId().substring(4))); } catch (NumberFormatException ignored) {}
            }
        }
        return "CMP-" + (max + 1);
    }

    private boolean isBlankOrAll(String value) {
        return value == null || value.isBlank() || "All".equalsIgnoreCase(value.trim());
    }

    private String csv(String value) {
        if (value == null) return "";
        String s = value;
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private String nowIso() {
        return LocalDateTime.now().format(SlaService.ISO_FMT);
    }
}
