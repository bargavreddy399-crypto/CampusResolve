package com.campusresolve.ui;

import com.campusresolve.model.Complaint;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.service.ApiClient;
import com.campusresolve.ui.components.BadgeRenderer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Connected multi-user desktop view backed by the shared Spring Boot REST API
 * (PostgreSQL). Shares live complaint records, overdue SLA flags, assignments,
 * confirmations, and reopenings with the mobile-friendly Streamlit student portal.
 */
public class ConnectedPortalFrame extends JFrame {

    private final User currentUser;
    private final ApiClient apiClient;
    private final Runnable onSignOut;

    private final DefaultTableModel model;
    private final JTable table;
    private final JTextArea detailArea = new JTextArea(6, 36);
    private final JLabel statusBar = new JLabel("Connected to shared API.");
    private List<Complaint> rows = new ArrayList<>();

    public ConnectedPortalFrame(User currentUser, ApiClient apiClient, Runnable onSignOut) {
        super("CampusResolve (Connected API) — " + currentUser.getRole().getLabel() + " · " + currentUser.getFullName());
        this.currentUser = currentUser;
        this.apiClient = apiClient;
        this.onSignOut = onSignOut;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1220, 760);
        setMinimumSize(new Dimension(1020, 640));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(0, 12));
        getContentPane().setBackground(Theme.CANVAS_BG);

        // Top Navy Header
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(Theme.NAVY_DARK);
        top.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("CAMPUSRESOLVE · Connected Multi-User Mode");
        h1.setFont(Theme.FONT_SECTION);
        h1.setForeground(Color.WHITE);
        JLabel sub = new JLabel(currentUser.displayLabel() + " | Server: " + apiClient.getBaseUrl());
        sub.setFont(Theme.FONT_SMALL);
        sub.setForeground(Theme.TEXT_ON_DARK_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JPanel topBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topBtns.setOpaque(false);
        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> loadComplaints());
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

        // Center Table + Detail panel
        JPanel center = new JPanel(new BorderLayout(0, 12));
        center.setOpaque(false);
        center.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 18));

        model = new DefaultTableModel(
                new String[]{"ID", "Title", "Location", "Category", "Priority", "Status", "Overdue", "Assigned To", "Due At"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(4).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.PRIORITY));
        table.getColumnModel().getColumn(5).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        table.getColumnModel().getColumn(6).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.DUPLICATE));
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                showDetails(table.getSelectedRow());
            }
        });

        JPanel tableCard = new JPanel(new BorderLayout(0, 8));
        tableCard.setBackground(Theme.CARD_BG);
        tableCard.setBorder(Theme.cardBorder());
        tableCard.add(new JScrollPane(table), BorderLayout.CENTER);

        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setBackground(new Color(0xF8, 0xFA, 0xFC));
        JPanel detailCard = new JPanel(new BorderLayout(0, 8));
        detailCard.setBackground(Theme.CARD_BG);
        detailCard.setBorder(Theme.cardBorder());
        detailCard.add(new JScrollPane(detailArea), BorderLayout.CENTER);
        detailCard.add(buildRoleActions(), BorderLayout.SOUTH);

        JPanel split = new JPanel(new GridLayout(2, 1, 0, 12));
        split.setOpaque(false);
        split.add(tableCard);
        split.add(detailCard);
        center.add(split, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        statusBar.setFont(Theme.FONT_SMALL);
        statusBar.setForeground(Theme.TEXT_MUTED);
        statusBar.setBorder(BorderFactory.createEmptyBorder(4, 20, 10, 20));
        add(statusBar, BorderLayout.SOUTH);

        loadComplaints();
    }

    private JPanel buildRoleActions() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        bar.setOpaque(false);

        if (currentUser.getRole() == UserRole.ADMIN) {
            JButton reviewBtn = new JButton("Confirm Priority Review");
            reviewBtn.addActionListener(e -> adminReviewSelected());
            JButton assignBtn = new JButton("Assign Staff");
            assignBtn.setBackground(Theme.BLUE_PRIMARY);
            assignBtn.setForeground(Color.WHITE);
            assignBtn.addActionListener(e -> adminAssignSelected());
            bar.add(reviewBtn);
            bar.add(assignBtn);
        } else if (currentUser.getRole() == UserRole.MAINTENANCE_STAFF) {
            JButton statusBtn = new JButton("Update Status & Remarks");
            statusBtn.setBackground(Theme.GREEN_SOLID);
            statusBtn.setForeground(Color.WHITE);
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

    private void loadComplaints() {
        statusBar.setText("Loading complaints from " + apiClient.getBaseUrl() + " ...");
        new SwingWorker<List<Complaint>, Void>() {
            @Override protected List<Complaint> doInBackground() throws Exception {
                return apiClient.fetchComplaints();
            }
            @Override protected void done() {
                try {
                    rows = get();
                    model.setRowCount(0);
                    int overdueCount = 0;
                    for (Complaint c : rows) {
                        if (c.isOverdue()) overdueCount++;
                        String due = c.getDueAt() == null ? "-" : c.getDueAt().replace('T', ' ');
                        if (due.length() > 16) due = due.substring(0, 16);
                        String assigned = (c.getAssignedToName() == null || c.getAssignedToName().isBlank()) ? "Unassigned" : c.getAssignedToName();
                        model.addRow(new Object[]{
                                c.getId(), c.getTitle(), c.getBuilding() + " / " + c.getLocation(),
                                c.getCategory(), c.getFinalPriority(), c.getStatus(),
                                c.isOverdue() ? "OVERDUE" : "-", assigned, due
                        });
                    }
                    statusBar.setText("Loaded " + rows.size() + " complaint(s) · Overdue: " + overdueCount);
                    if (!rows.isEmpty()) {
                        table.setRowSelectionInterval(0, 0);
                        showDetails(0);
                    }
                } catch (Exception ex) {
                    statusBar.setText("Error: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void showDetails(int idx) {
        if (idx < 0 || idx >= rows.size()) return;
        Complaint c = rows.get(idx);
        detailArea.setText(c.getId() + " — " + c.getTitle()
                + (c.isOverdue() ? "  [OVERDUE]" : "")
                + "\nSubmitter: " + c.getSubmittedByName() + " (" + c.getSubmittedByUserId() + ")"
                + " | Assigned: " + (c.getAssignedToName().isBlank() ? "Unassigned" : c.getAssignedToName() + " (" + c.getAssignedToUserId() + ")")
                + "\nCategory: " + c.getCategory() + " | Priority: " + c.getFinalPriority()
                + " (Reviewed: " + (c.isPriorityReviewed() ? "Yes" : "No") + ")"
                + " | Reopened: " + c.getReopenedCount()
                + "\nDue At: " + (c.getDueAt() == null ? "-" : c.getDueAt().replace('T', ' '))
                + " | Resolved At: " + (c.getResolvedAt() == null ? "-" : c.getResolvedAt().replace('T', ' '))
                + " | Confirmed At: " + (c.getConfirmedAt() == null ? "-" : c.getConfirmedAt().replace('T', ' '))
                + "\nDuplicates: " + (c.hasPotentialDuplicates() ? c.getDuplicateOfIds() : "None")
                + "\n\nDescription:\n" + c.getDescription()
                + "\n\nResolution Remarks:\n" + (c.getResolutionRemarks().isBlank() ? "None yet." : c.getResolutionRemarks()));
    }

    private void adminReviewSelected() {
        Complaint c = selected();
        if (c == null) return;
        JComboBox<String> prioBox = new JComboBox<>(new String[]{"High", "Medium", "Low"});
        prioBox.setSelectedItem(c.getFinalPriority());
        JComboBox<String> catBox = new JComboBox<>(Complaint.CATEGORIES.toArray(new String[0]));
        catBox.setSelectedItem(c.getCategory());
        JTextField note = new JTextField("Reviewed by Administrator.");
        int ok = JOptionPane.showConfirmDialog(this, new Object[]{"Category:", catBox, "Final Priority:", prioBox, "Note:", note},
                "Review " + c.getId(), JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        try {
            apiClient.reviewComplaint(c.getId(), String.valueOf(catBox.getSelectedItem()), String.valueOf(prioBox.getSelectedItem()), true, note.getText());
            loadComplaints();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Review Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void adminAssignSelected() {
        Complaint c = selected();
        if (c == null) return;
        JComboBox<String> staffBox = new JComboBox<>(new String[]{"STAFF-01", "STAFF-02", "STAFF-03"});
        JTextField note = new JTextField("Inspect and resolve promptly.");
        int ok = JOptionPane.showConfirmDialog(this, new Object[]{"Maintenance Staff ID:", staffBox, "Note:", note},
                "Assign " + c.getId(), JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        try {
            apiClient.assignStaff(c.getId(), String.valueOf(staffBox.getSelectedItem()), note.getText());
            loadComplaints();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Assign Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void staffUpdateSelected() {
        Complaint c = selected();
        if (c == null) return;
        JComboBox<String> stBox = new JComboBox<>(new String[]{"In Progress", "Resolved"});
        JTextField remarks = new JTextField(c.getResolutionRemarks());
        int ok = JOptionPane.showConfirmDialog(this, new Object[]{"New Status:", stBox, "Resolution Remarks:", remarks},
                "Update " + c.getId(), JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        try {
            apiClient.updateStatus(c.getId(), String.valueOf(stBox.getSelectedItem()), remarks.getText());
            loadComplaints();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Update Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void studentSubmitDialog() {
        JTextField title = new JTextField();
        JComboBox<String> bldg = new JComboBox<>(Complaint.SAMPLE_BUILDINGS.toArray(new String[0]));
        JComboBox<String> floor = new JComboBox<>(Complaint.SAMPLE_FLOORS.toArray(new String[0]));
        JTextField room = new JTextField();
        JTextArea desc = new JTextArea(4, 24);
        int ok = JOptionPane.showConfirmDialog(this,
                new Object[]{"Title:", title, "Building:", bldg, "Floor:", floor, "Room:", room, "Description:", new JScrollPane(desc)},
                "Submit New Complaint", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return;
        try {
            apiClient.createComplaint(title.getText(), desc.getText(), String.valueOf(bldg.getSelectedItem()),
                    String.valueOf(floor.getSelectedItem()), room.getText());
            loadComplaints();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Submit Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void studentConfirmSelected() {
        Complaint c = selected();
        if (c == null) return;
        try {
            apiClient.confirmResolution(c.getId());
            loadComplaints();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Confirm Error", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void studentReopenSelected() {
        Complaint c = selected();
        if (c == null) return;
        String reason = JOptionPane.showInputDialog(this, "Why are you reopening " + c.getId() + "?");
        if (reason == null || reason.isBlank()) return;
        try {
            apiClient.reopenComplaint(c.getId(), reason);
            loadComplaints();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Reopen Error", JOptionPane.WARNING_MESSAGE);
        }
    }
}
