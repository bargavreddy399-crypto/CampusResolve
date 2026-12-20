package com.campusresolve;

import com.campusresolve.config.AppSettings;
import com.campusresolve.config.DatabaseConfig;
import com.campusresolve.db.DatabaseManager;
import com.campusresolve.model.AnalysisResult;
import com.campusresolve.model.AnalyticsSummary;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.ComplaintStatus;
import com.campusresolve.model.MaintenanceAssignment;
import com.campusresolve.model.PythonHealthStatus;
import com.campusresolve.model.ResolutionEvent;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.repository.AnalyticsRepository;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.repository.UserRepository;
import com.campusresolve.security.AuthorizationException;
import com.campusresolve.security.PasswordHasher;
import com.campusresolve.service.AuthService;
import com.campusresolve.service.ComplaintService;
import com.campusresolve.service.CsvExportService;
import com.campusresolve.service.PythonAnalyzerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class CampusResolveTest {

    private DatabaseManager dbManager;
    private ComplaintRepository repository;
    private UserRepository userRepository;
    private AnalyticsRepository analyticsRepository;
    private PythonAnalyzerService analyzerService;
    private AuthService authService;
    private ComplaintService complaintService;
    private CsvExportService csvExportService;

    @BeforeEach
    void setUp() throws SQLException {
        dbManager = new DatabaseManager(DatabaseConfig.inMemorySqlite());
        dbManager.initialize();
        repository = new ComplaintRepository(dbManager);
        userRepository = new UserRepository(dbManager);
        analyticsRepository = new AnalyticsRepository(repository);
        analyzerService = new PythonAnalyzerService();
        authService = new AuthService(userRepository);
        complaintService = new ComplaintService(repository, userRepository, analyzerService);
        csvExportService = new CsvExportService();
    }

    @AfterEach
    void tearDown() {
        dbManager.shutdown();
    }

    @Test
    void seedsSyntheticDemoDataAndUsersAutomatically() throws SQLException {
        List<Complaint> all = repository.findAll();
        assertEquals(15, all.size(), "Expected 15 synthetic demo complaints");
        assertTrue(all.stream().allMatch(Complaint::isDemo));

        List<User> users = userRepository.findAll();
        assertEquals(6, users.size(), "Expected 6 synthetic demo users across 3 roles");
        assertEquals(3, userRepository.findByRole(UserRole.MAINTENANCE_STAFF).size());
    }

    @Test
    void hashesAndVerifiesPasswordsWithUniqueSalts() {
        String h1 = PasswordHasher.hash("Campus@2026");
        String h2 = PasswordHasher.hash("Campus@2026");
        assertNotEquals(h1, h2, "Random salt should produce unique hashes");
        assertFalse(h1.contains("Campus@2026"), "Password must never be stored in plaintext");
        assertTrue(PasswordHasher.verify("Campus@2026", h1));
        assertFalse(PasswordHasher.verify("WrongPassword", h1));
    }

    @Test
    void authenticatesValidAndRejectsInvalidCredentials() throws SQLException {
        User student = authService.authenticate("STU-1001", "Student@123");
        assertEquals(UserRole.STUDENT_FACULTY, student.getRole());

        User admin = authService.authenticate("ADMIN-01", "Admin@123");
        assertEquals(UserRole.ADMIN, admin.getRole());

        User staff = authService.authenticate("STAFF-01", "Staff@123");
        assertEquals(UserRole.MAINTENANCE_STAFF, staff.getRole());

        assertThrows(IllegalArgumentException.class, () -> authService.authenticate("STU-1001", "WrongPass"));
        assertThrows(IllegalArgumentException.class, () -> authService.authenticate("UNKNOWN-99", "Student@123"));
        assertThrows(IllegalArgumentException.class, () -> authService.authenticate("", "Admin@123"));
    }

    @Test
    void enforcesRolePermissionsAndComplaintOwnership() throws SQLException {
        User student = authService.authenticate("STU-1001", "Student@123");
        User faculty = authService.authenticate("FAC-2001", "Faculty@123");
        User staff1 = authService.authenticate("STAFF-01", "Staff@123");
        User staff2 = authService.authenticate("STAFF-02", "Staff@123");
        User admin = authService.authenticate("ADMIN-01", "Admin@123");

        // Student submits complaint — ownership must bind to STU-1001
        Complaint c = new Complaint();
        c.setTitle("Broken bench in Lecture Hall 101");
        c.setDescription("Wooden bench leg is cracked and unstable in the front row.");
        c.setBuilding("Engineering Block A");
        c.setFloor("1st Floor");
        c.setRoomNumber("Room 101");
        c.setLocation("1st Floor — Room 101");
        c.setCategory("Classroom Equipment");
        c.setSuggestedPriority("Medium");
        c.setFinalPriority("Medium");
        Complaint saved = complaintService.submitComplaint(student, c, null);
        assertEquals("STU-1001", saved.getSubmittedByUserId());

        // Student can view own complaint, faculty cannot
        assertEquals(saved.getId(), complaintService.getComplaintForUser(student, saved.getId()).getId());
        assertThrows(AuthorizationException.class, () -> complaintService.getComplaintForUser(faculty, saved.getId()));

        // Student cannot assign staff or update status
        assertThrows(AuthorizationException.class,
                () -> complaintService.assignComplaint(student, saved.getId(), "STAFF-01", "Unauthorized"));
        assertThrows(AuthorizationException.class,
                () -> complaintService.updateStatusWithRemarks(student, saved.getId(), "Resolved", "Fake close"));

        // Maintenance staff cannot submit new student/faculty complaint or assign tasks
        assertThrows(AuthorizationException.class, () -> complaintService.submitComplaint(staff1, new Complaint(), null));
        assertThrows(AuthorizationException.class,
                () -> complaintService.assignComplaint(staff1, saved.getId(), "STAFF-02", "Unauthorized"));

        // Unassigned staff cannot view or update the complaint
        assertThrows(AuthorizationException.class, () -> complaintService.getComplaintForUser(staff1, saved.getId()));
        assertThrows(AuthorizationException.class,
                () -> complaintService.updateStatusWithRemarks(staff1, saved.getId(), "In Progress", "Trying"));

        // Admin assigns to STAFF-01 -> STAFF-01 can access, STAFF-02 still cannot
        complaintService.assignComplaint(admin, saved.getId(), "STAFF-01", "Inspect and repair bench.");
        assertEquals(saved.getId(), complaintService.getComplaintForUser(staff1, saved.getId()).getId());
        assertThrows(AuthorizationException.class, () -> complaintService.getComplaintForUser(staff2, saved.getId()));
    }

    @Test
    void executesCompleteEndToEndComplaintLifecycle() throws Exception {
        // 1. Student login
        User student = authService.authenticate("STU-1001", "Student@123");

        // 2. Python analysis
        AnalysisResult analysis = complaintService.analyzeDraft(
                "Exposed live wire sparking in Lab 204",
                "An exposed electric wire near the projector switchboard in Lab 204 is sparking with shock hazard.",
                "Engineering Block A",
                "2nd Floor — Lab 204",
                null
        );
        assertEquals("Electrical", analysis.getPredictedCategory());
        assertEquals("High", analysis.getSuggestedPriority());
        assertTrue(analysis.isRequiresHumanReview());

        // 3. Student submits complaint
        Complaint draft = new Complaint();
        draft.setTitle("Exposed live wire sparking in Lab 204");
        draft.setDescription("An exposed electric wire near the projector switchboard in Lab 204 is sparking with shock hazard.");
        draft.setBuilding("Engineering Block A");
        draft.setFloor("2nd Floor");
        draft.setRoomNumber("Lab 204");
        draft.setLocation("2nd Floor — Lab 204");
        draft.setCategory(analysis.getPredictedCategory());
        draft.setSuggestedPriority(analysis.getSuggestedPriority());
        draft.setFinalPriority(analysis.getSuggestedPriority());
        draft.setPriorityReason(analysis.getPriorityReason());
        Complaint submitted = complaintService.submitComplaint(student, draft, analysis);
        assertEquals("Pending", submitted.getStatus());
        assertFalse(submitted.isPriorityReviewed());

        // 4. Administrator reviews priority and assigns Maintenance Staff
        User admin = authService.authenticate("ADMIN-01", "Admin@123");
        Complaint forReview = complaintService.getComplaintForUser(admin, submitted.getId());
        forReview.setFinalPriority("High");
        forReview.setPriorityReviewed(true);
        complaintService.updateComplaintAsAdmin(admin, forReview, "Pending", "Verified high safety hazard.");
        complaintService.assignComplaint(admin, submitted.getId(), "STAFF-01", "Urgent electrical safety fix.");

        // 5. Maintenance Staff updates Pending -> In Progress -> Resolved with remarks
        User staff = authService.authenticate("STAFF-01", "Staff@123");
        complaintService.updateStatusWithRemarks(staff, submitted.getId(), "In Progress", "Isolated breaker and started rewiring.");
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.updateStatusWithRemarks(staff, submitted.getId(), "Resolved", "ok"),
                "Resolving requires meaningful remarks");
        complaintService.updateStatusWithRemarks(staff, submitted.getId(), "Resolved", "Replaced switchboard wiring and verified insulation.");

        // Staff cannot revert Resolved back to Pending
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.updateStatusWithRemarks(staff, submitted.getId(), "Pending", "Reopen attempt"));

        // 6. Student views updated status, remarks, and completion timestamp
        User studentAgain = authService.authenticate("STU-1001", "Student@123");
        Complaint tracked = complaintService.getComplaintForUser(studentAgain, submitted.getId());
        assertEquals("Resolved", tracked.getStatus());
        assertTrue(tracked.isPriorityReviewed());
        assertEquals("STAFF-01", tracked.getAssignedToUserId());
        assertEquals("Replaced switchboard wiring and verified insulation.", tracked.getResolutionRemarks());
        assertNotNull(tracked.getResolvedAt());

        List<MaintenanceAssignment> assignments = repository.findAssignments(submitted.getId());
        assertEquals(1, assignments.size());
        assertTrue(assignments.get(0).isActive());

        List<ResolutionEvent> history = complaintService.getHistoryForUser(studentAgain, submitted.getId());
        assertTrue(history.size() >= 4);
    }

    @Test
    void migratesLegacyDatabaseWithAutomaticBackupAndPreservesRecords(@TempDir Path tempDir) throws Exception {
        Path legacyDb = tempDir.resolve("legacy-v1.db");
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + legacyDb);
             Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE complaints (
                        id TEXT PRIMARY KEY,
                        title TEXT NOT NULL,
                        description TEXT NOT NULL,
                        building TEXT NOT NULL,
                        location TEXT NOT NULL,
                        submitted_at TEXT NOT NULL,
                        category TEXT NOT NULL,
                        suggested_priority TEXT NOT NULL,
                        final_priority TEXT NOT NULL,
                        priority_reason TEXT NOT NULL,
                        priority_reviewed INTEGER NOT NULL DEFAULT 0,
                        status TEXT NOT NULL DEFAULT 'Pending',
                        duplicate_of_ids TEXT NOT NULL DEFAULT '',
                        max_similarity REAL NOT NULL DEFAULT 0.0,
                        resolved_at TEXT,
                        is_demo INTEGER NOT NULL DEFAULT 0,
                        updated_at TEXT NOT NULL
                    )
                    """);
            stmt.execute("""
                    CREATE TABLE resolution_history (
                        history_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        complaint_id TEXT NOT NULL,
                        event_time TEXT NOT NULL,
                        old_status TEXT,
                        new_status TEXT NOT NULL,
                        note TEXT NOT NULL
                    )
                    """);
            stmt.execute("""
                    INSERT INTO complaints VALUES (
                        'CMP-9001','Legacy AC leak','Old complaint preserved across migration.',
                        'Science Block B','Room 305','2026-11-01T10:00:00','Water and Plumbing',
                        'Medium','Medium','Matched leak',1,'Pending','',0.0,NULL,0,'2026-11-01T10:00:00'
                    )
                    """);
        }

        DatabaseManager migrated = new DatabaseManager(DatabaseConfig.sqlite(legacyDb.toString()));
        migrated.initialize();
        assertNotNull(migrated.getLastBackupPath(), "Backup file must be created before migration");
        assertTrue(Files.exists(migrated.getLastBackupPath()));

        ComplaintRepository migRepo = new ComplaintRepository(migrated);
        Optional<Complaint> preserved = migRepo.findById("CMP-9001");
        assertTrue(preserved.isPresent(), "Existing complaint record must survive migration");
        assertEquals("Legacy AC leak", preserved.get().getTitle());
        assertEquals("STU-1001", preserved.get().getSubmittedByUserId());
        migrated.shutdown();
    }

    @Test
    void createsComplaintWithUniqueIdAndHistory() throws SQLException {
        Complaint c = new Complaint();
        c.setTitle("Broken ceiling fan in Room 302");
        c.setDescription("The ceiling fan near the back row stopped spinning and makes a loud buzzing sound.");
        c.setBuilding("Engineering Block A");
        c.setLocation("Room 302");
        c.setCategory("Electrical");
        c.setSuggestedPriority("Medium");
        c.setFinalPriority("Medium");
        c.setPriorityReason("Matched maintenance keyword: broken.");
        c.setPriorityReviewed(true);
        c.setStatus(ComplaintStatus.PENDING.getLabel());

        Complaint saved = complaintService.registerComplaint(c, null);
        assertNotNull(saved.getId());
        assertTrue(saved.getId().startsWith("CMP-"));
        assertTrue(repository.findById(saved.getId()).isPresent());
        assertEquals(1, repository.findHistory(saved.getId()).size());
    }

    @Test
    void rejectsInvalidComplaintInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.validateComplaintInput("", "Valid description text", "Block A", "Room 1"));
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.validateComplaintInput("Hi", "Valid description text", "Block A", "Room 1"));
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.validateComplaintInput("Valid title", "short", "Block A", "Room 1"));
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.validateComplaintInput("Valid title", "Valid description text", "", "Room 1"));
        assertThrows(IllegalArgumentException.class,
                () -> complaintService.validateComplaintInput("Valid title", "Valid description text", "Block A", ""));
    }

    @Test
    void searchesAndFiltersComplaintsAccurately() throws SQLException {
        List<Complaint> electrical = repository.search("", "Electrical", "All", "All");
        assertTrue(electrical.size() >= 2);
        assertTrue(electrical.stream().allMatch(c -> "Electrical".equals(c.getCategory())));

        List<Complaint> byId = repository.search("CMP-1003", "All", "All", "All");
        assertEquals(1, byId.size());

        List<Complaint> highPending = repository.search("", "All", "High", "Pending");
        assertFalse(highPending.isEmpty());
    }

    @Test
    void computesRealAnalyticsFromDatabase() throws SQLException {
        AnalyticsSummary summary = analyticsRepository.computeSummary();
        assertEquals(15, summary.totalComplaints());
        assertEquals(summary.totalComplaints(),
                summary.pendingCount() + summary.inProgressCount() + summary.resolvedCount());
        assertTrue(summary.potentialDuplicateCount() >= 2);
        assertNotNull(summary.averageResolutionHours());
        assertFalse(summary.categoryDistribution().isEmpty());
    }

    @Test
    void persistsAndLoadsAppSettings() throws SQLException {
        AppSettings custom = new AppSettings("python", 0.62, 35);
        repository.saveSettings(custom);
        AppSettings loaded = repository.loadSettings();
        assertEquals(0.62, loaded.getSimilarityThreshold(), 0.001);
        assertEquals(35, loaded.getAnalysisTimeoutSeconds());
    }

    @Test
    void exportsCsvWithLifecycleFieldsAndEscaping(@TempDir Path tempDir) throws Exception {
        User student = authService.authenticate("STU-1001", "Student@123");
        Complaint c = new Complaint();
        c.setTitle("Leak, near \"Room 101\"");
        c.setDescription("=SUM(A1:A2) formula test");
        c.setBuilding("Block A");
        c.setFloor("1st Floor");
        c.setRoomNumber("Room 101");
        c.setLocation("1st Floor — Room 101");
        c.setCategory("Water and Plumbing");
        c.setSuggestedPriority("High");
        c.setFinalPriority("High");
        c.setPriorityReason("Matched leak");
        c.setStatus("Pending");
        complaintService.submitComplaint(student, c, null);

        Path csv = tempDir.resolve("report.csv");
        int count = csvExportService.exportToCsv(repository.findAll(), csv);
        assertEquals(16, count);

        String content = Files.readString(csv);
        assertTrue(content.contains("Submitted By"));
        assertTrue(content.contains("Assigned To"));
        assertTrue(content.contains("Resolution Remarks"));
        assertTrue(content.contains("\"Leak, near \"\"Room 101\"\"\""));
        assertTrue(content.contains("'=SUM(A1:A2) formula test"));
    }

    @Test
    void handlesMissingPythonExecutableGracefully() {
        PythonHealthStatus status = analyzerService.checkHealth("definitely-not-a-real-python-binary-xyz", 5);
        assertFalse(status.available());
        assertNotNull(status.message());
    }

    @Test
    void integratesWithPythonAnalyzerOverJson() throws Exception {
        PythonHealthStatus health = analyzerService.checkHealth("python", 20);
        assertTrue(health.available(), "Python health check failed: " + health.message());

        AnalysisResult result = complaintService.analyzeDraft(
                "Water pipe burst and flooding Science Block corridor",
                "Major water pipe leak outside the ground floor restroom flooding the corridor and making floor slippery.",
                "Science Block B",
                "Ground Floor Corridor",
                null
        );

        assertEquals("Water and Plumbing", result.getPredictedCategory());
        assertEquals("High", result.getSuggestedPriority());
        assertTrue(result.isRequiresHumanReview());
        assertTrue(result.getPotentialDuplicates().stream()
                .anyMatch(d -> "CMP-1003".equals(d.getComplaintId())));
    }

    @Test
    void persistsComplaintsAndHistoryAcrossDatabaseReopen(@TempDir Path tempDir) throws SQLException {
        Path dbFile = tempDir.resolve("persist-test.db");

        DatabaseManager firstManager = new DatabaseManager(DatabaseConfig.sqlite(dbFile.toString()));
        firstManager.initialize();
        ComplaintRepository firstRepo = new ComplaintRepository(firstManager);
        UserRepository firstUsers = new UserRepository(firstManager);
        AuthService firstAuth = new AuthService(firstUsers);
        ComplaintService firstService = new ComplaintService(firstRepo, firstUsers, analyzerService);

        User student = firstAuth.authenticate("STU-1001", "Student@123");
        User admin = firstAuth.authenticate("ADMIN-01", "Admin@123");
        User staff = firstAuth.authenticate("STAFF-02", "Staff@123");

        Complaint created = new Complaint();
        created.setTitle("Water dispenser leaking in Library");
        created.setDescription("The cold water dispenser near the first floor study desk is leaking onto the carpet.");
        created.setBuilding("Central Library");
        created.setFloor("1st Floor");
        created.setRoomNumber("Study Area");
        created.setLocation("1st Floor — Study Area");
        created.setCategory("Water and Plumbing");
        created.setSuggestedPriority("Medium");
        created.setFinalPriority("Medium");
        created.setPriorityReason("Matched leaking keyword.");
        Complaint saved = firstService.submitComplaint(student, created, null);
        firstService.assignComplaint(admin, saved.getId(), "STAFF-02", "Inspect dispenser valve.");
        firstService.updateStatusWithRemarks(staff, saved.getId(), "In Progress", "Shut valve, ordering gasket.");
        firstManager.shutdown();

        DatabaseManager secondManager = new DatabaseManager(DatabaseConfig.sqlite(dbFile.toString()));
        secondManager.initialize();
        ComplaintRepository secondRepo = new ComplaintRepository(secondManager);
        assertEquals(16, secondRepo.findAll().size());
        Complaint reloaded = secondRepo.findById(saved.getId()).orElseThrow();
        assertEquals("STU-1001", reloaded.getSubmittedByUserId());
        assertEquals("STAFF-02", reloaded.getAssignedToUserId());
        assertEquals("In Progress", reloaded.getStatus());
        assertEquals("Shut valve, ordering gasket.", reloaded.getResolutionRemarks());
        assertEquals(1, secondRepo.findAssignments(saved.getId()).size());
        assertEquals(3, secondRepo.findHistory(saved.getId()).size());
        secondManager.shutdown();
    }
}
