package com.campusresolve.ui;

import com.campusresolve.db.DatabaseManager;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.repository.AnalyticsRepository;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.repository.UserRepository;
import com.campusresolve.service.ComplaintService;
import com.campusresolve.service.CsvExportService;
import com.campusresolve.service.PythonAnalyzerService;

import javax.swing.JFrame;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;

/**
 * Role-aware main application window.
 * Renders the appropriate portal based on the authenticated user's role:
 * - ADMIN: full dashboard, registration, complaints, review & assignment, analytics, settings
 * - STUDENT_FACULTY: submit complaint + track own complaints and resolution remarks
 * - MAINTENANCE_STAFF: view assigned tasks, update Pending -> In Progress -> Resolved + remarks
 */
public class MainFrame extends JFrame {

    private final User currentUser;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentArea = new JPanel(cardLayout);
    private final SidebarPanel sidebar;

    // Admin panels
    private DashboardPanel dashboardPanel;
    private NewComplaintPanel newComplaintPanel;
    private AllComplaintsPanel allComplaintsPanel;
    private ComplaintDetailsPanel detailsPanel;
    private AnalyticsPanel analyticsPanel;
    private SettingsPanel settingsPanel;

    // Student / Faculty panels
    private StudentSubmitPanel studentSubmitPanel;
    private StudentComplaintsPanel studentComplaintsPanel;

    // Maintenance Staff panel
    private StaffTasksPanel staffTasksPanel;

    public MainFrame(
            User currentUser,
            DatabaseManager dbManager,
            ComplaintRepository complaintRepository,
            UserRepository userRepository,
            AnalyticsRepository analyticsRepository,
            PythonAnalyzerService analyzerService,
            ComplaintService complaintService,
            CsvExportService csvExportService,
            Runnable onSignOut
    ) {
        super("CampusResolve — " + currentUser.getRole().getLabel() + " Portal (" + currentUser.getFullName() + ")");
        this.currentUser = currentUser;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1140, 740));
        setSize(1320, 820);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        sidebar = new SidebarPanel(currentUser, this::navigateTo, () -> {
            dispose();
            onSignOut.run();
        });
        add(sidebar, BorderLayout.WEST);

        contentArea.setBackground(Theme.CANVAS_BG);
        add(contentArea, BorderLayout.CENTER);

        if (currentUser.getRole() == UserRole.ADMIN) {
            dashboardPanel = new DashboardPanel(
                    analyticsRepository,
                    complaintRepository,
                    this::navigateTo,
                    this::openComplaintDetails
            );
            newComplaintPanel = new NewComplaintPanel(
                    complaintService,
                    createdId -> {
                        refreshAllViews();
                        openComplaintDetails(createdId);
                    }
            );
            allComplaintsPanel = new AllComplaintsPanel(
                    complaintRepository,
                    csvExportService,
                    this::openComplaintDetails
            );
            detailsPanel = new ComplaintDetailsPanel(
                    complaintRepository,
                    userRepository,
                    complaintService,
                    currentUser,
                    this::refreshAllViews
            );
            analyticsPanel = new AnalyticsPanel(analyticsRepository);
            settingsPanel = new SettingsPanel(
                    complaintRepository,
                    dbManager,
                    analyzerService,
                    this::refreshAllViews
            );

            contentArea.add(dashboardPanel, SidebarPanel.PAGE_DASHBOARD);
            contentArea.add(newComplaintPanel, SidebarPanel.PAGE_NEW);
            contentArea.add(allComplaintsPanel, SidebarPanel.PAGE_ALL);
            contentArea.add(detailsPanel, SidebarPanel.PAGE_DETAILS);
            contentArea.add(analyticsPanel, SidebarPanel.PAGE_ANALYTICS);
            contentArea.add(settingsPanel, SidebarPanel.PAGE_SETTINGS);
            refreshAllViews();
            navigateTo(SidebarPanel.PAGE_DASHBOARD);
        } else if (currentUser.getRole() == UserRole.STUDENT_FACULTY) {
            studentSubmitPanel = new StudentSubmitPanel(
                    currentUser,
                    complaintService,
                    createdId -> {
                        navigateTo(SidebarPanel.PAGE_STUDENT_MINE);
                        studentComplaintsPanel.selectComplaint(createdId);
                    }
            );
            studentComplaintsPanel = new StudentComplaintsPanel(currentUser, complaintService);
            contentArea.add(studentSubmitPanel, SidebarPanel.PAGE_STUDENT_SUBMIT);
            contentArea.add(studentComplaintsPanel, SidebarPanel.PAGE_STUDENT_MINE);
            navigateTo(SidebarPanel.PAGE_STUDENT_SUBMIT);
        } else {
            staffTasksPanel = new StaffTasksPanel(currentUser, complaintService);
            contentArea.add(staffTasksPanel, SidebarPanel.PAGE_STAFF_TASKS);
            navigateTo(SidebarPanel.PAGE_STAFF_TASKS);
        }
    }

    public void navigateTo(String pageKey) {
        sidebar.setActive(pageKey);
        if (currentUser.getRole() == UserRole.ADMIN) {
            switch (pageKey) {
                case SidebarPanel.PAGE_DASHBOARD -> dashboardPanel.refreshData();
                case SidebarPanel.PAGE_ALL -> allComplaintsPanel.refreshTable();
                case SidebarPanel.PAGE_DETAILS -> detailsPanel.reloadList(null);
                case SidebarPanel.PAGE_ANALYTICS -> analyticsPanel.refreshData();
                case SidebarPanel.PAGE_SETTINGS -> settingsPanel.loadSettings();
                default -> {}
            }
        } else if (currentUser.getRole() == UserRole.STUDENT_FACULTY) {
            if (SidebarPanel.PAGE_STUDENT_MINE.equals(pageKey)) {
                studentComplaintsPanel.refreshData();
            }
        } else {
            if (SidebarPanel.PAGE_STAFF_TASKS.equals(pageKey)) {
                staffTasksPanel.refreshData();
            }
        }
        cardLayout.show(contentArea, pageKey);
    }

    public void openComplaintDetails(String complaintId) {
        if (detailsPanel == null) return;
        sidebar.setActive(SidebarPanel.PAGE_DETAILS);
        detailsPanel.reloadList(complaintId);
        cardLayout.show(contentArea, SidebarPanel.PAGE_DETAILS);
    }

    public void refreshAllViews() {
        if (currentUser.getRole() == UserRole.ADMIN) {
            if (dashboardPanel != null) dashboardPanel.refreshData();
            if (allComplaintsPanel != null) allComplaintsPanel.refreshTable();
            if (detailsPanel != null) detailsPanel.reloadList(null);
            if (analyticsPanel != null) analyticsPanel.refreshData();
            if (settingsPanel != null) settingsPanel.loadSettings();
        }
    }
}
