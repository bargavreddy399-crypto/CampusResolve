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
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Student / Faculty personal complaint tracker showing ONLY complaints owned by the logged-in user.
 */
public class StudentComplaintsPanel extends JPanel {

    private final User currentUser;
    private final ComplaintService complaintService;

    private final MetricCard totalCard = new MetricCard("My Complaints", "0", "Submitted by you", Theme.BLUE_PRIMARY);
    private final MetricCard pendingCard = new MetricCard("Pending", "0", "Under review", Theme.BLUE_ACCENT);
    private final MetricCard inProgressCard = new MetricCard("In Progress", "0", "Being repaired", Theme.ORANGE_SOLID);
    private final MetricCard resolvedCard = new MetricCard("Resolved", "0", "Completed", Theme.GREEN_SOLID);

    private final DefaultTableModel tableModel;
    private final JTable table;
    private final JTextArea detailsArea = new JTextArea(6, 30);
    private final DefaultTableModel historyModel;

    private List<Complaint> myComplaints = new ArrayList<>();

    public StudentComplaintsPanel(User currentUser, ComplaintService complaintService) {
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
        JLabel h1 = new JLabel("My Submitted Complaints");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("Viewing complaints submitted by " + currentUser.displayLabel() + ".");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(sub);

        JButton refreshBtn = new JButton("Refresh Status");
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
        kpis.add(totalCard);
        kpis.add(pendingCard);
        kpis.add(inProgressCard);
        kpis.add(resolvedCard);
        body.add(kpis, BorderLayout.NORTH);

        JPanel split = new JPanel(new GridLayout(2, 1, 0, 14));
        split.setOpaque(false);

        JPanel tableCard = new JPanel(new BorderLayout(0, 8));
        tableCard.setBackground(Theme.CARD_BG);
        tableCard.setBorder(Theme.cardBorder());
        tableModel = new DefaultTableModel(
                new String[]{"ID", "Title", "Location", "Category", "Priority", "Status", "Assigned To", "Submitted"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(4).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.PRIORITY));
        table.getColumnModel().getColumn(5).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                showSelectedDetails(table.getSelectedRow());
            }
        });
        tableCard.add(new JScrollPane(table), BorderLayout.CENTER);
        split.add(tableCard);

        JPanel detailGrid = new JPanel(new GridLayout(1, 2, 14, 0));
        detailGrid.setOpaque(false);

        JPanel remarksCard = new JPanel(new BorderLayout(0, 8));
        remarksCard.setBackground(Theme.CARD_BG);
        remarksCard.setBorder(Theme.cardBorder());
        JLabel remTitle = new JLabel("Complaint Details & Resolution Remarks");
        remTitle.setFont(Theme.FONT_SECTION);
        detailsArea.setEditable(false);
        detailsArea.setLineWrap(true);
        detailsArea.setWrapStyleWord(true);
        detailsArea.setBackground(new java.awt.Color(0xF8, 0xFA, 0xFC));
        detailsArea.setText("Select a complaint above to view full details and maintenance resolution remarks.");
        remarksCard.add(remTitle, BorderLayout.NORTH);
        remarksCard.add(new JScrollPane(detailsArea), BorderLayout.CENTER);

        JPanel histCard = new JPanel(new BorderLayout(0, 8));
        histCard.setBackground(Theme.CARD_BG);
        histCard.setBorder(Theme.cardBorder());
        JLabel histTitle = new JLabel("Status Timeline");
        histTitle.setFont(Theme.FONT_SECTION);
        historyModel = new DefaultTableModel(new String[]{"Timestamp", "Status Update", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable histTable = new JTable(historyModel);
        histCard.add(histTitle, BorderLayout.NORTH);
        histCard.add(new JScrollPane(histTable), BorderLayout.CENTER);

        detailGrid.add(remarksCard);
        detailGrid.add(histCard);
        split.add(detailGrid);

        body.add(split, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            myComplaints = complaintService.listVisibleComplaints(currentUser);
            int pending = 0, inProg = 0, resolved = 0;
            tableModel.setRowCount(0);
            for (Complaint c : myComplaints) {
                if ("Pending".equalsIgnoreCase(c.getStatus())) pending++;
                else if ("In Progress".equalsIgnoreCase(c.getStatus())) inProg++;
                else if ("Resolved".equalsIgnoreCase(c.getStatus())) resolved++;

                String assigned = (c.getAssignedToName() == null || c.getAssignedToName().isBlank())
                        ? "Awaiting assignment"
                        : c.getAssignedToName();
                String submitted = c.getSubmittedAt() == null ? "" : c.getSubmittedAt().replace('T', ' ');
                if (submitted.length() > 16) submitted = submitted.substring(0, 16);

                tableModel.addRow(new Object[]{
                        c.getId(),
                        c.getTitle(),
                        c.getBuilding() + " / " + c.getLocation(),
                        c.getCategory(),
                        c.getFinalPriority(),
                        c.getStatus(),
                        assigned,
                        submitted
                });
            }
            totalCard.setValue(String.valueOf(myComplaints.size()));
            pendingCard.setValue(String.valueOf(pending));
            inProgressCard.setValue(String.valueOf(inProg));
            resolvedCard.setValue(String.valueOf(resolved));

            if (!myComplaints.isEmpty()) {
                table.setRowSelectionInterval(0, 0);
                showSelectedDetails(0);
            } else {
                detailsArea.setText("You have not submitted any complaints yet. Use \"Submit Complaint\" to report a campus issue.");
                historyModel.setRowCount(0);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error loading your complaints: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void selectComplaint(String id) {
        refreshData();
        for (int i = 0; i < myComplaints.size(); i++) {
            if (myComplaints.get(i).getId().equals(id)) {
                table.setRowSelectionInterval(i, i);
                showSelectedDetails(i);
                break;
            }
        }
    }

    private void showSelectedDetails(int row) {
        if (row < 0 || row >= myComplaints.size()) return;
        Complaint c = myComplaints.get(row);
        String resolvedInfo = (c.getResolvedAt() == null || c.getResolvedAt().isBlank())
                ? "Not resolved yet"
                : c.getResolvedAt().replace('T', ' ');
        String remarks = c.getResolutionRemarks().isBlank()
                ? "No resolution remarks posted yet."
                : c.getResolutionRemarks();
        String assigned = (c.getAssignedToName() == null || c.getAssignedToName().isBlank())
                ? "Pending administrator assignment"
                : c.getAssignedToName() + " (" + c.getAssignedToUserId() + ")";

        detailsArea.setText("ID: " + c.getId()
                + "\nLocation: " + c.getBuilding() + " — " + c.getLocation()
                + "\nCategory: " + c.getCategory()
                + " | Priority: " + c.getFinalPriority()
                + (c.isPriorityReviewed() ? " (Reviewed)" : " (Pending Admin Review)")
                + "\nAssigned To: " + assigned
                + "\nCompleted At: " + resolvedInfo
                + "\n\nDescription:\n" + c.getDescription()
                + "\n\nResolution Remarks:\n" + remarks);

        try {
            List<ResolutionEvent> events = complaintService.getHistoryForUser(currentUser, c.getId());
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
}
