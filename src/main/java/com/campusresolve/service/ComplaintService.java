package com.campusresolve.service;

import com.campusresolve.config.AppSettings;
import com.campusresolve.model.AnalysisResult;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.ComplaintStatus;
import com.campusresolve.model.DuplicateMatch;
import com.campusresolve.model.ResolutionEvent;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.repository.UserRepository;
import com.campusresolve.security.AuthorizationException;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Coordinates validation, Python analysis, duplicate flagging, persistence,
 * and strict server/service-layer role-based authorization (RBAC).
 */
public class ComplaintService {

    private final ComplaintRepository repository;
    private final UserRepository userRepository;
    private final PythonAnalyzerService analyzerService;

    public ComplaintService(ComplaintRepository repository, PythonAnalyzerService analyzerService) {
        this(repository, null, analyzerService);
    }

    public ComplaintService(ComplaintRepository repository, UserRepository userRepository,
                            PythonAnalyzerService analyzerService) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.analyzerService = analyzerService;
    }

    public void validateComplaintInput(String title, String description, String building, String location) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Complaint title is required.");
        }
        if (title.trim().length() < 4) {
            throw new IllegalArgumentException("Complaint title must be at least 4 characters long.");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Complaint description is required.");
        }
        if (description.trim().length() < 10) {
            throw new IllegalArgumentException("Please provide a slightly more detailed description (at least 10 characters).");
        }
        if (building == null || building.isBlank()) {
            throw new IllegalArgumentException("Campus building is required.");
        }
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("Specific location (room/floor/corridor) is required.");
        }
    }

    public AnalysisResult analyzeDraft(
            String title,
            String description,
            String building,
            String location,
            String excludeId
    ) throws SQLException, PythonAnalyzerService.AnalysisException {
        AppSettings settings = repository.loadSettings();
        List<Complaint> existing = repository.findAll();
        return analyzerService.analyze(
                settings.getPythonExecutable(),
                settings.getAnalysisTimeoutSeconds(),
                title,
                description,
                building,
                location,
                settings.getSimilarityThreshold(),
                excludeId,
                existing
        );
    }

    /**
     * Backward-compatible registration method for internal tests.
     */
    public Complaint registerComplaint(Complaint complaint, AnalysisResult optionalAnalysis) throws SQLException {
        return persistComplaintInternal(complaint, optionalAnalysis);
    }

    /**
     * Authorized complaint submission: Students/Faculty and Admins only.
     * Automatically binds ownership to the authenticated user.
     */
    public Complaint submitComplaint(User actor, Complaint complaint, AnalysisResult optionalAnalysis) throws SQLException {
        requireAuthenticated(actor);
        if (actor.getRole() == UserRole.MAINTENANCE_STAFF) {
            throw new AuthorizationException("Maintenance staff cannot submit new student/faculty complaints.");
        }
        complaint.setSubmittedByUserId(actor.getUserId());
        complaint.setSubmittedByName(actor.getFullName());
        if (actor.getRole() == UserRole.STUDENT_FACULTY) {
            // Students/Faculty cannot self-finalize priority review or assign staff.
            complaint.setPriorityReviewed(false);
            complaint.setAssignedToUserId(null);
            complaint.setStatus(ComplaintStatus.PENDING.getLabel());
        }
        return persistComplaintInternal(complaint, optionalAnalysis);
    }

    /**
     * Authorized complaint listing scoped to the caller's role.
     */
    public List<Complaint> listVisibleComplaints(User actor) throws SQLException {
        requireAuthenticated(actor);
        return switch (actor.getRole()) {
            case ADMIN -> repository.findAll();
            case STUDENT_FACULTY -> repository.findBySubmitter(actor.getUserId());
            case MAINTENANCE_STAFF -> repository.findByAssignee(actor.getUserId());
        };
    }

    /**
     * Authorized single-complaint lookup. Throws AuthorizationException if user lacks access.
     */
    public Complaint getComplaintForUser(User actor, String complaintId) throws SQLException {
        requireAuthenticated(actor);
        Complaint c = repository.findById(complaintId)
                .orElseThrow(() -> new IllegalArgumentException("Complaint not found: " + complaintId));
        if (!canViewComplaint(actor, c)) {
            throw new AuthorizationException("You do not have permission to view complaint " + complaintId + ".");
        }
        return c;
    }

    public List<ResolutionEvent> getHistoryForUser(User actor, String complaintId) throws SQLException {
        getComplaintForUser(actor, complaintId); // verifies ownership / assignment / admin role
        return repository.findHistory(complaintId);
    }

    public boolean canViewComplaint(User actor, Complaint complaint) {
        if (actor == null || complaint == null) return false;
        return switch (actor.getRole()) {
            case ADMIN -> true;
            case STUDENT_FACULTY -> actor.getUserId().equalsIgnoreCase(complaint.getSubmittedByUserId());
            case MAINTENANCE_STAFF -> actor.getUserId().equalsIgnoreCase(complaint.getAssignedToUserId());
        };
    }

    /**
     * Admin-only assignment of a complaint to a Maintenance Staff employee.
     */
    public void assignComplaint(User actor, String complaintId, String staffUserId, String note) throws SQLException {
        requireRole(actor, UserRole.ADMIN, "Only Administrators can assign complaints to maintenance staff.");
        if (staffUserId == null || staffUserId.isBlank()) {
            throw new IllegalArgumentException("Please select a maintenance staff member.");
        }
        if (userRepository != null) {
            Optional<User> target = userRepository.findById(staffUserId);
            if (target.isEmpty() || target.get().getRole() != UserRole.MAINTENANCE_STAFF) {
                throw new IllegalArgumentException("Selected user is not a valid maintenance staff employee: " + staffUserId);
            }
        }
        repository.assignComplaint(complaintId, staffUserId.trim(), actor.getUserId(), note);
    }

    /**
     * Admin-only full complaint update (details, priority override, category, human review).
     */
    public void updateComplaintAsAdmin(User actor, Complaint updated, String oldStatus, String note) throws SQLException {
        requireRole(actor, UserRole.ADMIN, "Only Administrators can edit complaint details and final priority.");
        validateComplaintInput(updated.getTitle(), updated.getDescription(), updated.getBuilding(), updated.getLocation());
        repository.update(updated, oldStatus, note, actor.getUserId());
    }

    /**
     * Status update and resolution remarks allowed for:
     * - Admins (any complaint)
     * - Maintenance Staff (ONLY complaints assigned to them; enforces Pending -> In Progress -> Resolved)
     */
    public void updateStatusWithRemarks(User actor, String complaintId, String newStatus,
                                        String resolutionRemarks) throws SQLException {
        requireAuthenticated(actor);
        if (actor.getRole() == UserRole.STUDENT_FACULTY) {
            throw new AuthorizationException("Students and faculty cannot update complaint status or resolution remarks.");
        }
        Complaint existing = repository.findById(complaintId)
                .orElseThrow(() -> new IllegalArgumentException("Complaint not found: " + complaintId));

        if (actor.getRole() == UserRole.MAINTENANCE_STAFF
                && !actor.getUserId().equalsIgnoreCase(existing.getAssignedToUserId())) {
            throw new AuthorizationException("You can only update complaints assigned to you.");
        }

        String oldStatus = existing.getStatus();
        String targetStatus = ComplaintStatus.fromLabel(newStatus).getLabel();

        if (actor.getRole() == UserRole.MAINTENANCE_STAFF) {
            if (!isValidStaffTransition(oldStatus, targetStatus)) {
                throw new IllegalArgumentException(
                        "Invalid status transition (" + oldStatus + " → " + targetStatus + "). Follow: Pending → In Progress → Resolved."
                );
            }
        }

        String cleanedRemarks = resolutionRemarks == null ? "" : resolutionRemarks.trim();
        if (ComplaintStatus.RESOLVED.getLabel().equals(targetStatus) && cleanedRemarks.length() < 5) {
            throw new IllegalArgumentException("Please enter resolution remarks (at least 5 characters) when marking a complaint Resolved.");
        }

        String note = cleanedRemarks.isEmpty()
                ? actor.getFullName() + " changed status from " + oldStatus + " to " + targetStatus + "."
                : actor.getFullName() + " set status to " + targetStatus + ": " + cleanedRemarks;
        repository.updateStatus(complaintId, targetStatus, note, cleanedRemarks, actor.getUserId());
    }

    public boolean isValidStaffTransition(String currentStatus, String nextStatus) {
        if (currentStatus == null || nextStatus == null) return false;
        if (currentStatus.equalsIgnoreCase(nextStatus)) return true; // allow updating remarks without changing status
        if ("Pending".equalsIgnoreCase(currentStatus)) {
            return "In Progress".equalsIgnoreCase(nextStatus) || "Resolved".equalsIgnoreCase(nextStatus);
        }
        if ("In Progress".equalsIgnoreCase(currentStatus)) {
            return "Resolved".equalsIgnoreCase(nextStatus);
        }
        return false; // Resolved cannot revert backwards by staff
    }

    private Complaint persistComplaintInternal(Complaint complaint, AnalysisResult optionalAnalysis) throws SQLException {
        validateComplaintInput(
                complaint.getTitle(),
                complaint.getDescription(),
                complaint.getBuilding(),
                complaint.getLocation()
        );

        complaint.setTitle(complaint.getTitle().trim());
        complaint.setDescription(complaint.getDescription().trim());
        complaint.setBuilding(complaint.getBuilding().trim());
        complaint.setLocation(complaint.getLocation().trim());

        if (optionalAnalysis != null) {
            List<DuplicateMatch> dups = optionalAnalysis.getPotentialDuplicates();
            if (!dups.isEmpty()) {
                String dupIds = dups.stream()
                        .map(DuplicateMatch::getComplaintId)
                        .collect(Collectors.joining(", "));
                double maxSim = dups.stream()
                        .mapToDouble(DuplicateMatch::getCombinedScore)
                        .max()
                        .orElse(0.0);
                complaint.setDuplicateOfIds(dupIds);
                complaint.setMaxSimilarity(maxSim);
            }
        }
        return repository.insert(complaint);
    }

    private void requireAuthenticated(User actor) {
        if (actor == null || actor.getUserId() == null || actor.getUserId().isBlank()) {
            throw new AuthorizationException("Authentication required.");
        }
    }

    private void requireRole(User actor, UserRole required, String message) {
        requireAuthenticated(actor);
        if (actor.getRole() != required) {
            throw new AuthorizationException(message);
        }
    }
}
