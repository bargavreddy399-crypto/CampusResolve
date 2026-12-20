package com.campusresolve.ui;

import com.campusresolve.model.Complaint;
import com.campusresolve.model.ResolutionEvent;
import com.campusresolve.model.User;
import com.campusresolve.service.ComplaintService;
import com.campusresolve.ui.components.BadgeRenderer;
import com.campusresolve.ui.components.MetricCard;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Maintenance Staff portal strictly scoped to complaints assigned to the logged-in employee.
 */
public class StaffTasksPanel extends JPanel {

    private final User currentUser;
    private final ComplaintService complaintService;

    private final MetricCard assignedCard = new MetricCard("Assigned Tasks", "0", "Assigned to you", Theme.BLUE_PRIMARY);
    private final MetricCard pendingCard = new MetricCard("Pending", "0", "Not started", Theme.BLUE_ACCENT);
    private final MetricCard inProgressCard = new MetricCard("In Progress", "0", "Work underway", Theme.ORANGE_SOLID);
    private final MetricCard resolvedCard = new MetricCard("Resolved", "0", "Completed by team", Theme.GREEN_SOLID);

    private final DefaultTableModel taskModel;
    private final JTable taskTable;
    private final JTextArea detailArea = new JTextArea(6, 28);
    private final JComboBox<String> statusCombo = new JComboBox<>(new String[]{"Pending", "In Progress", "Resolved"});
    private final JTextArea remarksArea = new JTextArea(4, 28);
    private final JLabel completionLabel = new JLabel("Completed At: -");
    private final JButton updateBtn = new JButton("Update Status & Save Remarks");
    private final DefaultTableModel historyModel;

    private List<Complaint> assignedList = new ArrayList<>();
    private Complaint selectedComplaint;

    public StaffTasksPanel(User currentUser, ComplaintService complaintService) {
        this.currentUser = currentUser;
        this.complaintService = complaintService;

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("My Assigned Maintenance Tasks");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("Signed in as " + currentUser.displayLabel()
                + " — showing only complaints assigned to you.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JButton refreshBtn = new JButton("Refresh Tasks");
        refreshBtn.addActionListener(e -> refreshData());
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        right.setOpaque(false);
        right.add(refreshBtn);
        header.add(titles, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);

        JPanel kpis = new JPanel(new GridLayout(1, 4, 14, 0));
        kpis.setOpaque(false);
        kpis.add(assignedCard);
        kpis.add(pendingCard);
        kpis.add(inProgressCard);
        kpis.add(resolvedCard);
        body.add(kpis, BorderLayout.NORTH);

        JPanel split = new JPanel(new GridLayout(1, 2, 16, 0));
        split.setOpaque(false);

        // Left: Assigned complaints list + history
        JPanel leftStack = new JPanel(new GridLayout(2, 1, 0, 12));
        leftStack.setOpaque(false);

        JPanel listCard = new JPanel(new BorderLayout(0, 8));
        listCard.setBackground(Theme.CARD_BG);
        listCard.setBorder(Theme.cardBorder());
        listCard.add(section("Assigned Complaints"), BorderLayout.NORTH);
        taskModel = new DefaultTableModel(new String[]{"ID", "Title", "Location", "Priority", "Status"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        taskTable = new JTable(taskModel);
        taskTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        taskTable.getColumnModel().getColumn(3).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.PRIORITY));
        taskTable.getColumnModel().getColumn(4).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        taskTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && taskTable.getSelectedRow() >= 0) {
                loadSelected(taskTable.getSelectedRow());
            }
        });
        listCard.add(new JScrollPane(taskTable), BorderLayout.CENTER);
        leftStack.add(listCard);

        JPanel histCard = new JPanel(new BorderLayout(0, 8));
        histCard.setBackground(Theme.CARD_BG);
        histCard.setBorder(Theme.cardBorder());
        histCard.add(section("Task History"), BorderLayout.NORTH);
        historyModel = new DefaultTableModel(new String[]{"Timestamp", "Transition", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        histCard.add(new JScrollPane(new JTable(historyModel)), BorderLayout.CENTER);
        leftStack.add(histCard);

        // Right: Task details & update form
        JPanel workCard = new JPanel(new BorderLayout(0, 12));
        workCard.setBackground(Theme.CARD_BG);
        workCard.setBorder(Theme.cardBorder());
        workCard.add(section("Work Order Details & Resolution"), BorderLayout.NORTH);

        JPanel workBody = new JPanel();
        workBody.setOpaque(false);
        workBody.setLayout(new BoxLayout(workBody, BoxLayout.Y_AXIS));

        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setBackground(new Color(0xF8, 0xFA, 0xFC));
        detailArea.setText("Select an assigned complaint to inspect location details and record work progress.");
        JScrollPane detScroll = new JScrollPane(detailArea);
        detScroll.setAlignmentX(LEFT_ALIGNMENT);
        workBody.add(detScroll);
        workBody.add(Box.createVerticalStrut(12));

        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        statusRow.setOpaque(false);
        statusRow.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sLbl = new JLabel("Update Status (Pending → In Progress → Resolved):");
        sLbl.setFont(Theme.FONT_BODY_BOLD);
        statusRow.add(sLbl);
        statusRow.add(statusCombo);
        workBody.add(statusRow);
        workBody.add(Box.createVerticalStrut(8));

        completionLabel.setFont(Theme.FONT_SMALL.deriveFont(java.awt.Font.BOLD));
        completionLabel.setForeground(Theme.TEXT_SECONDARY);
        completionLabel.setAlignmentX(LEFT_ALIGNMENT);
        workBody.add(completionLabel);
        workBody.add(Box.createVerticalStrut(8));

        JLabel remLbl = new JLabel("Resolution Remarks (required when marking Resolved):");
        remLbl.setFont(Theme.FONT_BODY_BOLD);
        remLbl.setForeground(Theme.TEXT_SECONDARY);
        remLbl.setAlignmentX(LEFT_ALIGNMENT);
        workBody.add(remLbl);
        workBody.add(Box.createVerticalStrut(4));

        remarksArea.setLineWrap(true);
        remarksArea.setWrapStyleWord(true);
        JScrollPane remScroll = new JScrollPane(remarksArea);
        remScroll.setAlignmentX(LEFT_ALIGNMENT);
        workBody.add(remScroll);

        workCard.add(workBody, BorderLayout.CENTER);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnRow.setOpaque(false);
        updateBtn.setBackground(Theme.GREEN_SOLID);
        updateBtn.setForeground(Color.WHITE);
        updateBtn.setFont(Theme.FONT_BODY_BOLD);
        updateBtn.addActionListener(e -> saveUpdate());
        btnRow.add(updateBtn);
        workCard.add(btnRow, BorderLayout.SOUTH);

        split.add(leftStack);
        split.add(workCard);
        body.add(split, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            assignedList = complaintService.listVisibleComplaints(currentUser);
            int pending = 0, inProg = 0, resolved = 0;
            taskModel.setRowCount(0);
            for (Complaint c : assignedList) {
                if ("Pending".equalsIgnoreCase(c.getStatus())) pending++;
                else if ("In Progress".equalsIgnoreCase(c.getStatus())) inProg++;
                else if ("Resolved".equalsIgnoreCase(c.getStatus())) resolved++;

                taskModel.addRow(new Object[]{
                        c.getId(),
                        c.getTitle(),
                        c.getBuilding() + " / " + c.getLocation(),
                        c.getFinalPriority(),
                        c.getStatus()
                });
            }
            assignedCard.setValue(String.valueOf(assignedList.size()));
            pendingCard.setValue(String.valueOf(pending));
            inProgressCard.setValue(String.valueOf(inProg));
            resolvedCard.setValue(String.valueOf(resolved));

            if (!assignedList.isEmpty()) {
                int idx = 0;
                if (selectedComplaint != null) {
                    for (int i = 0; i < assignedList.size(); i++) {
                        if (assignedList.get(i).getId().equals(selectedComplaint.getId())) {
                            idx = i;
                            break;
                        }
                    }
                }
                taskTable.setRowSelectionInterval(idx, idx);
                loadSelected(idx);
            } else {
                selectedComplaint = null;
                detailArea.setText("No complaints are currently assigned to you.");
                remarksArea.setText("");
                completionLabel.setText("Completed At: -");
                historyModel.setRowCount(0);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error loading tasks: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void loadSelected(int row) {
        if (row < 0 || row >= assignedList.size()) return;
        selectedComplaint = assignedList.get(row);
        String floorRoom = (selectedComplaint.getFloor().isBlank() && selectedComplaint.getRoomNumber().isBlank())
                ? selectedComplaint.getLocation()
                : selectedComplaint.getBuilding() + " | Floor: " + selectedComplaint.getFloor() + " | Room/Area: " + selectedComplaint.getRoomNumber() + " (" + selectedComplaint.getLocation() + ")";

        detailArea.setText("ID: " + selectedComplaint.getId() + " — " + selectedComplaint.getTitle()
                + "\nCategory: " + selectedComplaint.getCategory()
                + " | Priority: " + selectedComplaint.getFinalPriority()
                + "\nLocation: " + floorRoom
                + "\nSubmitted By: " + (selectedComplaint.getSubmittedByName().isBlank() ? selectedComplaint.getSubmittedByUserId() : selectedComplaint.getSubmittedByName())
                + "\n\nDescription:\n" + selectedComplaint.getDescription());

        statusCombo.setSelectedItem(selectedComplaint.getStatus());
        remarksArea.setText(selectedComplaint.getResolutionRemarks());
        completionLabel.setText("Completed At: " + (selectedComplaint.getResolvedAt() == null || selectedComplaint.getResolvedAt().isBlank()
                ? "Not completed yet"
                : selectedComplaint.getResolvedAt().replace('T', ' ')));

        try {
            List<ResolutionEvent> events = complaintService.getHistoryForUser(currentUser, selectedComplaint.getId());
            historyModel.setRowCount(0);
            for (ResolutionEvent ev : events) {
                String t = ev.getEventTime() == null ? "" : ev.getEventTime().replace('T', ' ');
                String tr = (ev.getOldStatus() == null || ev.getOldStatus().isBlank())
                        ? "Created → " + ev.getNewStatus()
                        : ev.getOldStatus() + " → " + ev.getNewStatus();
                historyModel.addRow(new Object[]{t, tr, ev.getNote()});
            }
        } catch (Exception ex) {
            historyModel.setRowCount(0);
        }
    }

    private void saveUpdate() {
        if (selectedComplaint == null) {
            JOptionPane.showMessageDialog(this, "Select a task first.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String newStatus = String.valueOf(statusCombo.getSelectedItem());
        String remarks = remarksArea.getText().trim();
        try {
            complaintService.updateStatusWithRemarks(currentUser, selectedComplaint.getId(), newStatus, remarks);
            JOptionPane.showMessageDialog(this,
                    "Updated " + selectedComplaint.getId() + " to status: " + newStatus + ".",
                    "Task Updated", JOptionPane.INFORMATION_MESSAGE);
            refreshData();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Update Blocked", JOptionPane.WARNING_MESSAGE);
        }
    }

    private JLabel section(String text) {
        JLabel l = new JLabel(text);
        l.setFont(Theme.FONT_SECTION);
        l.setForeground(Theme.TEXT_PRIMARY);
        return l;
    }
}
