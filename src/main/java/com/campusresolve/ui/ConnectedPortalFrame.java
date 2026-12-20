package com.campusresolve.ui;

import com.campusresolve.model.Complaint;
import com.campusresolve.model.MaintenanceAssignment;
import com.campusresolve.model.ResolutionEvent;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.service.ApiClient;
import com.campusresolve.ui.components.BadgeRenderer;
import com.campusresolve.ui.components.MetricCard;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Full-featured connected multi-user desktop portal backed by the shared Spring Boot
 * REST API (Render + Neon PostgreSQL) or local Docker API.
 * Keeps all network calls asynchronous inside SwingWorker so the UI stays responsive.
 */
public class ConnectedPortalFrame extends JFrame {

    private final User currentUser;
    private final ApiClient apiClient;
    private final Runnable onSignOut;

    private final MetricCard totalCard = new MetricCard("Total", "0", "Visible records", Theme.BLUE_PRIMARY);
    private final MetricCard pendingCard = new MetricCard("Pending", "0", "Awaiting triage", Theme.BLUE_ACCENT);
    private final MetricCard inProgressCard = new MetricCard("In Progress", "0", "Active work", Theme.ORANGE_SOLID);
    private final MetricCard resolvedCard = new MetricCard("Resolved / Closed", "0", "Completed", Theme.GREEN_SOLID);
    private final MetricCard overdueCard = new MetricCard("Overdue SLA", "0", "Past deadline", Theme.RED_SOLID);

    private final JTextField searchField = new JTextField(16);
    private final JComboBox<String> categoryFilter;
    private final JComboBox<String> priorityFilter = new JComboBox<>(new String[]{"All", "High", "Medium", "Low"});
    private final JComboBox<String> statusFilter = new JComboBox<>(new String[]{"All", "Pending", "In Progress", "Resolved", "Closed", "Reopened"});
    private final JCheckBox overdueCheck = new JCheckBox("Overdue only");

    private final DefaultTableModel model;
    private final JTable table;
    private final JTextArea detailArea = new JTextArea(7, 36);
    private final DefaultTableModel historyModel;
    private final JLabel statusBar = new JLabel("Connected to shared API.");

    private List<Complaint> rows = new ArrayList<>();
    private List<User> staffCache = new ArrayList<>();

    public ConnectedPortalFrame(User currentUser, ApiClient apiClient, Runnable onSignOut) {
        super("CampusResolve Cloud — " + currentUser.getRole().getLabel() + " · " + currentUser.getFullName());
        this.currentUser = currentUser;
        this.apiClient = apiClient;
        this.onSignOut = onSignOut;

        List<String> cats = new ArrayList<>();
        cats.add("All");
        cats.addAll(Complaint.CATEGORIES);
        categoryFilter = new JComboBox<>(cats.toArray(new String[0]));

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 800);
        setMinimumSize(new Dimension(1080, 680));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(0, 10));
        getContentPane().setBackground(Theme.CANVAS_BG);

        // Top Navy Header
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(Theme.NAVY_DARK);
        top.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("CAMPUSRESOLVE · Cloud Multi-User Mode");
        h1.setFont(Theme.FONT_SECTION);
        h1.setForeground(Color.WHITE);
        JLabel sub = new JLabel(currentUser.displayLabel() + "  |  API: " + apiClient.getBaseUrl());
        sub.setFont(Theme.FONT_SMALL);
        sub.setForeground(Theme.TEXT_ON_DARK_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JPanel topBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topBtns.setOpaque(false);
        if (currentUser.getRole() == UserRole.ADMIN) {
            JButton slaBtn = new JButton("SLA Settings");
            slaBtn.addActionListener(e -> openSlaDialog());
            JButton csvBtn = new JButton("Export CSV");
            csvBtn.addActionListener(e -> exportCloudCsv());
            topBtns.add(slaBtn);
            topBtns.add(csvBtn);
        }
        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> loadAllData());
        JButton signOutBtn = new JButton("Sign Out");
        signOutBtn.addActionListener(e -> {
            apiClient.logout();
            dispose();
            this.onSignOut.run();
        });
        topBtns.add(refreshBtn);
        topBtns.add(signOutBtn);

        top.add(titles, BorderLayout.WEST);
        top.add(topBtns, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        // Main Body
        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 18));

        JPanel kpis = new JPanel(new GridLayout(1, 5, 12, 0));
        kpis.setOpaque(false);
        kpis.add(totalCard);
        kpis.add(pendingCard);
        kpis.add(inProgressCard);
        kpis.add(resolvedCard);
        kpis.add(overdueCard);
        center.add(kpis, BorderLayout.NORTH);

        // Filter + Table Card
        JPanel tableCard = new JPanel(new BorderLayout(0, 8));
        tableCard.setBackground(Theme.CARD_BG);
        tableCard.setBorder(Theme.cardBorderCompact());

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filters.setOpaque(false);
        searchField.putClientProperty("JTextField.placeholderText", "Search ID, title, location...");
        overdueCheck.setOpaque(false);
        JButton applyBtn = new JButton("Apply Filter");
        applyBtn.addActionListener(e -> loadComplaintsOnly());
        filters.add(new JLabel("Search:"));
        filters.add(searchField);
        filters.add(new JLabel("Category:"));
        filters.add(categoryFilter);
        filters.add(new JLabel("Priority:"));
        filters.add(priorityFilter);
        filters.add(new JLabel("Status:"));
        filters.add(statusFilter);
        filters.add(overdueCheck);
        filters.add(applyBtn);
        tableCard.add(filters, BorderLayout.NORTH);

        model = new DefaultTableModel(
                new String[]{"ID", "Title", "Submitter", "Location", "Category", "Priority", "Status", "Overdue", "Assigned To", "Due At"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(5).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.PRIORITY));
        table.getColumnModel().getColumn(6).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        table.getColumnModel().getColumn(7).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.DUPLICATE));
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                loadSelectedDetail(rows.get(table.getSelectedRow()).getId());
            }
        });
        tableCard.add(new JScrollPane(table), BorderLayout.CENTER);

        // Bottom Split: Complaint Detail + Audit History Timeline
        JPanel bottomSplit = new JPanel(new GridLayout(1, 2, 12, 0));
        bottomSplit.setOpaque(false);

        JPanel detailCard = new JPanel(new BorderLayout(0, 8));
        detailCard.setBackground(Theme.CARD_BG);
        detailCard.setBorder(Theme.cardBorderCompact());
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setBackground(new Color(0xF8, 0xFA, 0xFC));
        detailArea.setText("Select a complaint above to view Python analysis, assignment log, and resolution remarks.");
        detailCard.add(new JScrollPane(detailArea), BorderLayout.CENTER);
        detailCard.add(buildRoleActions(), BorderLayout.SOUTH);

        JPanel histCard = new JPanel(new BorderLayout(0, 6));
        histCard.setBackground(Theme.CARD_BG);
        histCard.setBorder(Theme.cardBorderCompact());
        JLabel histHeading = new JLabel("Audit History Timeline");
        histHeading.setFont(Theme.FONT_SECTION);
        historyModel = new DefaultTableModel(new String[]{"Timestamp", "Transition", "Note", "By"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        histCard.add(histHeading, BorderLayout.NORTH);
        histCard.add(new JScrollPane(new JTable(historyModel)), BorderLayout.CENTER);

        bottomSplit.add(detailCard);
        bottomSplit.add(histCard);

        JPanel contentSplit = new JPanel(new GridLayout(2, 1, 0, 10));
        contentSplit.setOpaque(false);
        contentSplit.add(tableCard);
        contentSplit.add(bottomSplit);
        center.add(contentSplit, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        statusBar.setFont(Theme.FONT_SMALL);
        statusBar.setForeground(Theme.TEXT_MUTED);
        statusBar.setBorder(BorderFactory.createEmptyBorder(2, 20, 8, 20));
        add(statusBar, BorderLayout.SOUTH);

        loadAllData();
    }

    private JPanel buildRoleActions() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        bar.setOpaque(false);

        if (currentUser.getRole() == UserRole.ADMIN) {
            JButton reviewBtn = new JButton("Review Priority");
            reviewBtn.addActionListener(e -> adminReviewSelected());
            JButton assignBtn = new JButton("Assign Staff");
            assignBtn.setBackground(Theme.BLUE_PRIMARY);
            assignBtn.setForeground(Color.WHITE);
            assignBtn.setFont(Theme.FONT_BODY_BOLD);
            assignBtn.addActionListener(e -> adminAssignSelected());
            JButton updateBtn = new JButton("Update Status");
            updateBtn.addActionListener(e -> staffUpdateSelected());
            bar.add(reviewBtn);
            bar.add(assignBtn);
            bar.add(updateBtn);
        } else if (currentUser.getRole() == UserRole.MAINTENANCE_STAFF) {
            JButton statusBtn = new JButton("Update Status & Remarks");
            statusBtn.setBackground(Theme.GREEN_SOLID);
            statusBtn.setForeground(Color.WHITE);
            statusBtn.setFont(Theme.FONT_BODY_BOLD);
            statusBtn.addActionListener(e -> staffUpdateSelected());
            bar.add(statusBtn);
        } else {
            JButton newBtn = new JButton("+ Submit Complaint");
            newBtn.setBackground(Theme.BLUE_PRIMARY);
            newBtn.setForeground(Color.WHITE);
            newBtn.addActionListener(e -> studentSubmitDialog());
            JButton confirmBtn = new JButton("Confirm Resolved");
            confirmBtn.setBackground(Theme.GREEN_SOLID);
            confirmBtn.setForeground(Color.WHITE);
            confirmBtn.addActionListener(e -> studentConfirmSelected());
            JButton reopenBtn = new JButton("Reopen");
            reopenBtn.setForeground(Theme.RED_TEXT);
            reopenBtn.addActionListener(e -> studentReopenSelected());
            bar.add(newBtn);
            bar.add(confirmBtn);
            bar.add(reopenBtn);
        }
        return bar;
    }

    private Complaint selected() {
        int row = table.getSelectedRow();
        return (row >= 0 && row < rows.size()) ? rows.get(row) : null;
    }

    private void loadAllData() {
        statusBar.setText("Syncing with cloud API (free-tier server may take ~30s to wake) ...");
        new SwingWorker<Void, Void>() {
            private List<Complaint> fetchedRows;
            private ApiClient.CloudAnalytics analytics;
            private List<User> fetchedStaff = List.of();
            private Exception error;

            @Override protected Void doInBackground() {
                try {
                    fetchedRows = apiClient.fetchComplaints(
                            searchField.getText(),
                            String.valueOf(categoryFilter.getSelectedItem()),
                            String.valueOf(priorityFilter.getSelectedItem()),
                            String.valueOf(statusFilter.getSelectedItem()),
                            overdueCheck.isSelected()
                    );
                    if (currentUser.getRole() == UserRole.ADMIN) {
                        analytics = apiClient.fetchAnalytics();
                        fetchedStaff = apiClient.fetchMaintenanceStaff();
                    }
                } catch (Exception ex) {
                    error = ex;
                }
                return null;
            }

            @Override protected void done() {
                if (error != null) {
                    statusBar.setText("Sync error: " + error.getMessage());
                    JOptionPane.showMessageDialog(ConnectedPortalFrame.this, error.getMessage(), "API Error", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                rows = fetchedRows;
                staffCache = fetchedStaff;
                renderTableAndKpis(analytics);
            }
        }.execute();
    }

    private void loadComplaintsOnly() {
        statusBar.setText("Filtering complaints...");
        new SwingWorker<List<Complaint>, Void>() {
            @Override protected List<Complaint> doInBackground() throws Exception {
                return apiClient.fetchComplaints(
                        searchField.getText(),
                        String.valueOf(categoryFilter.getSelectedItem()),
                        String.valueOf(priorityFilter.getSelectedItem()),
                        String.valueOf(statusFilter.getSelectedItem()),
                        overdueCheck.isSelected()
                );
            }

            @Override protected void done() {
                try {
                    rows = get();
                    renderTableAndKpis(null);
                } catch (Exception ex) {
                    statusBar.setText("Filter error: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void renderTableAndKpis(ApiClient.CloudAnalytics serverAnalytics) {
        model.setRowCount(0);
        int pending = 0, inProg = 0, done = 0, overdue = 0;
        for (Complaint c : rows) {
            if ("Pending".equalsIgnoreCase(c.getStatus()) || "Reopened".equalsIgnoreCase(c.getStatus())) pending++;
            else if ("In Progress".equalsIgnoreCase(c.getStatus())) inProg++;
            else if ("Resolved".equalsIgnoreCase(c.getStatus()) || "Closed".equalsIgnoreCase(c.getStatus())) done++;
            if (c.isOverdue()) overdue++;

            String due = c.getDueAt() == null ? "-" : c.getDueAt().replace('T', ' ');
            if (due.length() > 16) due = due.substring(0, 16);
            String sub = c.getSubmittedByName().isBlank() ? c.getSubmittedByUserId() : c.getSubmittedByName();
            String assigned = c.getAssignedToName().isBlank() ? "Unassigned" : c.getAssignedToName();
            model.addRow(new Object[]{
                    c.getId(), c.getTitle(), sub, c.getBuilding() + " / " + c.getLocation(),
                    c.getCategory(), c.getFinalPriority(), c.getStatus(),
                    c.isOverdue() ? "OVERDUE" : "-", assigned, due
            });
        }

        if (serverAnalytics != null) {
            totalCard.setValue(String.valueOf(serverAnalytics.totalComplaints()));
            pendingCard.setValue(String.valueOf(serverAnalytics.pendingCount() + serverAnalytics.reopenedCount()));
            inProgressCard.setValue(String.valueOf(serverAnalytics.inProgressCount()));
            resolvedCard.setValue(String.valueOf(serverAnalytics.resolvedCount() + serverAnalytics.closedCount()));
            resolvedCard.setHint(String.format("%.1f%% resolution rate", serverAnalytics.resolutionRatePercent()));
            overdueCard.setValue(String.valueOf(serverAnalytics.overdueCount()));
            statusBar.setText("Synced " + rows.size() + " complaint(s) · Staff accounts available: " + staffCache.size()
                    + " · Duplicates flagged: " + serverAnalytics.potentialDuplicateCount());
        } else {
            totalCard.setValue(String.valueOf(rows.size()));
            pendingCard.setValue(String.valueOf(pending));
            inProgressCard.setValue(String.valueOf(inProg));
            resolvedCard.setValue(String.valueOf(done));
            overdueCard.setValue(String.valueOf(overdue));
            statusBar.setText("Showing " + rows.size() + " filtered complaint(s).");
        }

        if (!rows.isEmpty()) {
            table.setRowSelectionInterval(0, 0);
            loadSelectedDetail(rows.get(0).getId());
        } else {
            detailArea.setText("No complaints match the current view.");
            historyModel.setRowCount(0);
        }
    }

    private void loadSelectedDetail(String complaintId) {
        new SwingWorker<ApiClient.CloudComplaintDetail, Void>() {
            @Override protected ApiClient.CloudComplaintDetail doInBackground() throws Exception {
                return apiClient.fetchComplaintDetail(complaintId);
            }

            @Override protected void done() {
                try {
                    ApiClient.CloudComplaintDetail d = get();
                    Complaint c = d.complaint();
                    String assignInfo = d.assignments().stream()
                            .filter(MaintenanceAssignment::isActive)
                            .findFirst()
                            .map(a -> a.getAssignedToName() + " (" + a.getAssignedToUserId() + ") — " + a.getNote())
                            .orElse("Unassigned");

                    detailArea.setText(c.getId() + " — " + c.getTitle()
                            + (c.isOverdue() ? "  [OVERDUE]" : "")
                            + "\nSubmitter: " + c.getSubmittedByName() + " (" + c.getSubmittedByUserId() + ")"
                            + "\nLocation: " + c.getBuilding() + " · " + c.getLocation()
                            + "\nCategory: " + c.getCategory() + " | Priority: " + c.getFinalPriority()
                            + " (Suggested: " + c.getSuggestedPriority() + ", Reviewed: " + (c.isPriorityReviewed() ? "Yes" : "No") + ")"
                            + "\nPriority Reason: " + c.getPriorityReason()
                            + "\nPotential Duplicates: " + (c.hasPotentialDuplicates() ? c.getDuplicateOfIds() + String.format(" (max %.2f)", c.getMaxSimilarity()) : "None")
                            + "\nActive Assignment: " + assignInfo
                            + "\nReopened: " + c.getReopenedCount()
                            + " | Due: " + fmt(c.getDueAt()) + " | Resolved: " + fmt(c.getResolvedAt()) + " | Confirmed: " + fmt(c.getConfirmedAt())
                            + "\n\nDescription:\n" + c.getDescription()
                            + "\n\nResolution Remarks:\n" + (c.getResolutionRemarks().isBlank() ? "None yet." : c.getResolutionRemarks()));

                    historyModel.setRowCount(0);
                    for (ResolutionEvent ev : d.history()) {
                        String tr = (ev.getOldStatus() == null || ev.getOldStatus().isBlank())
                                ? "Created → " + ev.getNewStatus()
                                : ev.getOldStatus() + " → " + ev.getNewStatus();
                        historyModel.addRow(new Object[]{fmt(ev.getEventTime()), tr, ev.getNote(),
                                ev.getActorUserId() == null ? "-" : ev.getActorUserId()});
                    }
                } catch (Exception ex) {
                    statusBar.setText("Could not load details: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void adminReviewSelected() {
        Complaint c = selected();
        if (c == null) return;
        JComboBox<String> catBox = new JComboBox<>(Complaint.CATEGORIES.toArray(new String[0]));
        catBox.setSelectedItem(c.getCategory());
        JComboBox<String> prioBox = new JComboBox<>(new String[]{"High", "Medium", "Low"});
        prioBox.setSelectedItem(c.getFinalPriority());
        JCheckBox reviewed = new JCheckBox("Human review completed", true);
        JTextField note = new JTextField("Reviewed by Administrator.");
        int ok = JOptionPane.showConfirmDialog(this,
                new Object[]{"Category:", catBox, "Final Priority:", prioBox, reviewed, "Audit Note:", note},
                "Review " + c.getId(), JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        runAction(() -> apiClient.reviewComplaint(c.getId(), String.valueOf(catBox.getSelectedItem()),
                String.valueOf(prioBox.getSelectedItem()), reviewed.isSelected(), note.getText()),
                "Reviewed " + c.getId());
    }

    private void adminAssignSelected() {
        Complaint c = selected();
        if (c == null) return;
        if (staffCache.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "No MAINTENANCE_STAFF accounts exist on this server yet.\nProvision one locally with python\\provision_user.py and run the SQL in Neon.",
                    "No Staff Accounts", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JComboBox<User> staffBox = new JComboBox<>(staffCache.toArray(new User[0]));
        JTextField note = new JTextField("Inspect and resolve promptly.");
        int ok = JOptionPane.showConfirmDialog(this,
                new Object[]{"Maintenance Staff:", staffBox, "Instructions:", note},
                "Assign " + c.getId(), JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        User picked = (User) staffBox.getSelectedItem();
        if (picked == null) return;
        runAction(() -> apiClient.assignStaff(c.getId(), picked.getUserId(), note.getText()),
                "Assigned " + c.getId() + " to " + picked.getUserId());
    }

    private void staffUpdateSelected() {
        Complaint c = selected();
        if (c == null) return;
        JComboBox<String> stBox = new JComboBox<>(new String[]{"In Progress", "Resolved"});
        JTextField remarks = new JTextField(c.getResolutionRemarks());
        int ok = JOptionPane.showConfirmDialog(this,
                new Object[]{"New Status:", stBox, "Resolution Remarks (required for Resolved):", remarks},
                "Update " + c.getId(), JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        runAction(() -> apiClient.updateStatus(c.getId(), String.valueOf(stBox.getSelectedItem()), remarks.getText()),
                "Updated " + c.getId() + " status");
    }

    private void studentSubmitDialog() {
        JTextField title = new JTextField();
        JComboBox<String> bldg = new JComboBox<>(Complaint.SAMPLE_BUILDINGS.toArray(new String[0]));
        JComboBox<String> floor = new JComboBox<>(Complaint.SAMPLE_FLOORS.toArray(new String[0]));
        JTextField room = new JTextField();
        JTextArea desc = new JTextArea(4, 24);
        desc.setLineWrap(true);
        desc.setWrapStyleWord(true);
        int ok = JOptionPane.showConfirmDialog(this,
                new Object[]{"Title:", title, "Building:", bldg, "Floor:", floor, "Room:", room, "Description:", new JScrollPane(desc)},
                "Submit New Complaint", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        runAction(() -> apiClient.createComplaint(title.getText(), desc.getText(),
                String.valueOf(bldg.getSelectedItem()), String.valueOf(floor.getSelectedItem()), room.getText()),
                "Complaint submitted");
    }

    private void studentConfirmSelected() {
        Complaint c = selected();
        if (c == null) return;
        runAction(() -> apiClient.confirmResolution(c.getId()), "Confirmed resolution for " + c.getId());
    }

    private void studentReopenSelected() {
        Complaint c = selected();
        if (c == null) return;
        String reason = JOptionPane.showInputDialog(this, "Why are you reopening " + c.getId() + "?");
        if (reason == null || reason.isBlank()) return;
        runAction(() -> apiClient.reopenComplaint(c.getId(), reason), "Reopened " + c.getId());
    }

    private void openSlaDialog() {
        new SwingWorker<ApiClient.SlaConfig, Void>() {
            @Override protected ApiClient.SlaConfig doInBackground() throws Exception {
                return apiClient.fetchSlaConfig();
            }
            @Override protected void done() {
                try {
                    ApiClient.SlaConfig cur = get();
                    JSpinner high = new JSpinner(new SpinnerNumberModel(cur.highHours(), 1, 720, 1));
                    JSpinner med = new JSpinner(new SpinnerNumberModel(cur.mediumHours(), 1, 1440, 1));
                    JSpinner low = new JSpinner(new SpinnerNumberModel(cur.lowHours(), 1, 2160, 1));
                    int ok = JOptionPane.showConfirmDialog(ConnectedPortalFrame.this,
                            new Object[]{"High Priority SLA (hours):", high, "Medium Priority SLA (hours):", med, "Low Priority SLA (hours):", low},
                            "Configure SLA Deadlines", JOptionPane.OK_CANCEL_OPTION);
                    if (ok == JOptionPane.OK_OPTION) {
                        runAction(() -> apiClient.updateSlaConfig(
                                ((Number) high.getValue()).intValue(),
                                ((Number) med.getValue()).intValue(),
                                ((Number) low.getValue()).intValue()
                        ), "SLA deadlines updated");
                    }
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ConnectedPortalFrame.this, ex.getMessage(), "SLA Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void exportCloudCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("campusresolve-cloud-report-" + LocalDate.now() + ".csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path target = chooser.getSelectedFile().toPath();
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                return apiClient.exportCsv();
            }
            @Override protected void done() {
                try {
                    Files.writeString(target, get(), StandardCharsets.UTF_8);
                    JOptionPane.showMessageDialog(ConnectedPortalFrame.this, "Saved CSV to:\n" + target, "Export Complete", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ConnectedPortalFrame.this, ex.getMessage(), "Export Failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    @FunctionalInterface
    private interface ThrowingTask {
        void run() throws Exception;
    }

    private void runAction(ThrowingTask task, String successLabel) {
        statusBar.setText("Sending request to API...");
        new SwingWorker<Void, Void>() {
            private Exception err;
            @Override protected Void doInBackground() {
                try { task.run(); } catch (Exception ex) { err = ex; }
                return null;
            }
            @Override protected void done() {
                if (err != null) {
                    statusBar.setText("Error: " + err.getMessage());
                    JOptionPane.showMessageDialog(ConnectedPortalFrame.this, err.getMessage(), "Action Failed", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                statusBar.setText(successLabel + ".");
                loadAllData();
            }
        }.execute();
    }

    private String fmt(String iso) {
        if (iso == null || iso.isBlank()) return "-";
        String s = iso.replace('T', ' ');
        return s.length() > 16 ? s.substring(0, 16) : s;
    }
}
