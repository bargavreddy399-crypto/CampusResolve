package com.campusresolve.ui;

import com.campusresolve.model.AnalysisResult;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.DuplicateMatch;
import com.campusresolve.model.MaintenanceAssignment;
import com.campusresolve.model.ResolutionEvent;
import com.campusresolve.model.User;
import com.campusresolve.model.UserRole;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.repository.UserRepository;
import com.campusresolve.service.ComplaintService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Administrator complaint review & assignment panel:
 * - Shows submitter identity and building/floor/room location
 * - Allows reviewing Python suggestions and finalizing priority (human review)
 * - Assigns complaints to Maintenance Staff (recorded in maintenance_assignments)
 * - Preserves full resolution history audit log and on-demand duplicate re-analysis
 */
public class ComplaintDetailsPanel extends JPanel {

    private final ComplaintRepository repository;
    private final UserRepository userRepository;
    private final ComplaintService complaintService;
    private final User currentUser;
    private final Runnable onDataChanged;

    private final JComboBox<String> complaintPicker = new JComboBox<>();
    private final JLabel metaBadge = new JLabel("Select a complaint");
    private final JLabel submitterBadge = new JLabel("Submitted by: -");
    private final JTextField titleField = new JTextField();
    private final JTextField buildingField = new JTextField();
    private final JTextField locationField = new JTextField();
    private final JTextArea descriptionArea = new JTextArea(4, 28);
    private final JComboBox<String> categoryCombo = new JComboBox<>(Complaint.CATEGORIES.toArray(new String[0]));
    private final JLabel suggestedPriorityLabel = new JLabel("-");
    private final JComboBox<String> finalPriorityCombo = new JComboBox<>(new String[]{"High", "Medium", "Low"});
    private final JComboBox<String> statusCombo = new JComboBox<>(new String[]{"Pending", "In Progress", "Resolved"});
    private final JCheckBox reviewedCheck = new JCheckBox("Human review completed");
    private final JTextArea reasonArea = new JTextArea(3, 28);
    private final JTextField duplicateIdsField = new JTextField();
    private final JTextField remarksField = new JTextField();
    private final JTextField historyNoteField = new JTextField();

    private final JComboBox<User> staffCombo = new JComboBox<>();
    private final JTextField assignNoteField = new JTextField();
    private final JLabel currentAssigneeLabel = new JLabel("Currently assigned: Unassigned");
    private final DefaultTableModel historyModel;
    private final DefaultTableModel assignmentModel;

    private final JButton saveBtn = new JButton("Save Review & Changes");
    private final JButton reanalyzeBtn = new JButton("Re-run Python Analysis");
    private final JButton assignBtn = new JButton("Assign Staff");

    private Complaint currentComplaint;
    private boolean suppressingPickerEvent;
    private List<User> staffMembers = new ArrayList<>();

    public ComplaintDetailsPanel(
            ComplaintRepository repository,
            UserRepository userRepository,
            ComplaintService complaintService,
            User currentUser,
            Runnable onDataChanged
    ) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.complaintService = complaintService;
        this.currentUser = currentUser;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Top bar
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("Review, Assign & Resolution History");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        metaBadge.setFont(Theme.FONT_SUBTITLE);
        metaBadge.setForeground(Theme.TEXT_MUTED);
        submitterBadge.setFont(Theme.FONT_SMALL.deriveFont(java.awt.Font.BOLD));
        submitterBadge.setForeground(Theme.BLUE_PRIMARY);
        titles.add(h1);
        titles.add(Box.createVerticalStrut(2));
        titles.add(metaBadge);
        titles.add(submitterBadge);

        JPanel pickerPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        pickerPanel.setOpaque(false);
        pickerPanel.add(new JLabel("Complaint:"));
        pickerPanel.add(complaintPicker);
        complaintPicker.addActionListener(e -> {
            if (!suppressingPickerEvent && complaintPicker.getSelectedItem() != null) {
                String sel = String.valueOf(complaintPicker.getSelectedItem());
                String id = sel.split(" ")[0];
                loadComplaintById(id);
            }
        });

        header.add(titles, BorderLayout.WEST);
        header.add(pickerPanel, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        // Main grid: Left edit card, Right assignment + history cards
        JPanel split = new JPanel(new GridLayout(1, 2, 18, 0));
        split.setOpaque(false);

        JPanel editCard = new JPanel(new BorderLayout(0, 10));
        editCard.setBackground(Theme.CARD_BG);
        editCard.setBorder(Theme.cardBorder());
        JLabel editTitle = new JLabel("Admin Review & Status");
        editTitle.setFont(Theme.FONT_SECTION);
        editTitle.setForeground(Theme.TEXT_PRIMARY);
        editCard.add(editTitle, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 0, 4, 0);
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1;
        gc.gridx = 0;
        int r = 0;

        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        reasonArea.setEditable(false);
        reasonArea.setLineWrap(true);
        reasonArea.setWrapStyleWord(true);
        reasonArea.setBackground(new Color(0xF8, 0xFA, 0xFC));
        duplicateIdsField.setEditable(false);
        duplicateIdsField.setBackground(new Color(0xF8, 0xFA, 0xFC));
        reviewedCheck.setOpaque(false);

        gc.gridy = r++; form.add(wrap("Title", titleField), gc);

        JPanel locRow = new JPanel(new GridLayout(1, 2, 10, 0));
        locRow.setOpaque(false);
        locRow.add(wrap("Building", buildingField));
        locRow.add(wrap("Floor / Room / Location", locationField));
        gc.gridy = r++; form.add(locRow, gc);

        gc.gridy = r++;
        gc.weighty = 0.5;
        gc.fill = GridBagConstraints.BOTH;
        form.add(wrap("Description", new JScrollPane(descriptionArea)), gc);
        gc.weighty = 0;
        gc.fill = GridBagConstraints.HORIZONTAL;

        JPanel catStatusRow = new JPanel(new GridLayout(1, 3, 10, 0));
        catStatusRow.setOpaque(false);
        catStatusRow.add(wrap("Category", categoryCombo));
        catStatusRow.add(wrap("Final Priority", finalPriorityCombo));
        catStatusRow.add(wrap("Status", statusCombo));
        gc.gridy = r++; form.add(catStatusRow, gc);

        JPanel sugRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        sugRow.setOpaque(false);
        sugRow.add(new JLabel("Python Suggested Priority:"));
        suggestedPriorityLabel.setFont(Theme.FONT_BODY_BOLD);
        sugRow.add(suggestedPriorityLabel);
        sugRow.add(reviewedCheck);
        gc.gridy = r++; form.add(sugRow, gc);

        gc.gridy = r++; form.add(wrap("Priority Reason", new JScrollPane(reasonArea)), gc);
        gc.gridy = r++; form.add(wrap("Flagged Duplicate IDs (never auto-deleted)", duplicateIdsField), gc);
        remarksField.putClientProperty("JTextField.placeholderText", "Resolution remarks visible to student/faculty...");
        gc.gridy = r++; form.add(wrap("Resolution Remarks", remarksField), gc);
        historyNoteField.putClientProperty("JTextField.placeholderText", "Internal audit note for this update...");
        gc.gridy = r++; form.add(wrap("Audit Log Note", historyNoteField), gc);

        editCard.add(form, BorderLayout.CENTER);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnRow.setOpaque(false);
        reanalyzeBtn.setBackground(Theme.NAVY_ACTIVE);
        reanalyzeBtn.setForeground(Color.WHITE);
        reanalyzeBtn.addActionListener(e -> reanalyzeCurrent());
        saveBtn.setBackground(Theme.GREEN_SOLID);
        saveBtn.setForeground(Color.WHITE);
        saveBtn.setFont(Theme.FONT_BODY_BOLD);
        saveBtn.addActionListener(e -> saveChanges());
        btnRow.add(reanalyzeBtn);
        btnRow.add(saveBtn);
        editCard.add(btnRow, BorderLayout.SOUTH);

        // Right column: Assignment panel + History timeline
        JPanel rightStack = new JPanel(new BorderLayout(0, 14));
        rightStack.setOpaque(false);

        JPanel assignCard = new JPanel(new BorderLayout(0, 8));
        assignCard.setBackground(Theme.CARD_BG);
        assignCard.setBorder(Theme.cardBorder());
        JLabel assignTitle = new JLabel("Assign Maintenance Staff");
        assignTitle.setFont(Theme.FONT_SECTION);
        assignCard.add(assignTitle, BorderLayout.NORTH);

        JPanel assignControls = new JPanel();
        assignControls.setOpaque(false);
        assignControls.setLayout(new BoxLayout(assignControls, BoxLayout.Y_AXIS));
        currentAssigneeLabel.setFont(Theme.FONT_SMALL.deriveFont(java.awt.Font.BOLD));
        currentAssigneeLabel.setForeground(Theme.ORANGE_TEXT);
        currentAssigneeLabel.setAlignmentX(LEFT_ALIGNMENT);
        assignControls.add(currentAssigneeLabel);
        assignControls.add(Box.createVerticalStrut(6));

        JPanel staffPickRow = new JPanel(new BorderLayout(8, 0));
        staffPickRow.setOpaque(false);
        staffPickRow.setAlignmentX(LEFT_ALIGNMENT);
        staffPickRow.add(staffCombo, BorderLayout.CENTER);
        assignBtn.setBackground(Theme.BLUE_PRIMARY);
        assignBtn.setForeground(Color.WHITE);
        assignBtn.setFont(Theme.FONT_BODY_BOLD);
        assignBtn.addActionListener(e -> assignStaff());
        staffPickRow.add(assignBtn, BorderLayout.EAST);
        assignControls.add(staffPickRow);
        assignControls.add(Box.createVerticalStrut(6));

        assignNoteField.putClientProperty("JTextField.placeholderText", "Instructions for maintenance employee...");
        JPanel noteWrap = wrap("Assignment Note", assignNoteField);
        noteWrap.setAlignmentX(LEFT_ALIGNMENT);
        assignControls.add(noteWrap);
        assignControls.add(Box.createVerticalStrut(8));

        assignmentModel = new DefaultTableModel(new String[]{"Assigned To", "By", "Timestamp", "Active"}, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable assignTable = new JTable(assignmentModel);
        JScrollPane assignScroll = new JScrollPane(assignTable);
        assignScroll.setPreferredSize(new java.awt.Dimension(300, 95));
        assignScroll.setAlignmentX(LEFT_ALIGNMENT);
        assignControls.add(assignScroll);

        assignCard.add(assignControls, BorderLayout.CENTER);
        rightStack.add(assignCard, BorderLayout.NORTH);

        JPanel historyCard = new JPanel(new BorderLayout(0, 8));
        historyCard.setBackground(Theme.CARD_BG);
        historyCard.setBorder(Theme.cardBorder());
        JLabel histTitle = new JLabel("Resolution History Log");
        histTitle.setFont(Theme.FONT_SECTION);
        historyCard.add(histTitle, BorderLayout.NORTH);

        historyModel = new DefaultTableModel(new String[]{"Timestamp", "Transition", "Note", "By"}, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable historyTable = new JTable(historyModel);
        historyTable.getColumnModel().getColumn(0).setPreferredWidth(115);
        historyTable.getColumnModel().getColumn(1).setPreferredWidth(110);
        historyTable.getColumnModel().getColumn(2).setPreferredWidth(185);
        historyTable.getColumnModel().getColumn(3).setPreferredWidth(70);
        historyCard.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        rightStack.add(historyCard, BorderLayout.CENTER);

        split.add(editCard);
        split.add(rightStack);
        add(split, BorderLayout.CENTER);

        loadStaffList();
    }

    private void loadStaffList() {
        if (userRepository == null) return;
        try {
            staffMembers = userRepository.findByRole(UserRole.MAINTENANCE_STAFF);
            staffCombo.removeAllItems();
            for (User u : staffMembers) {
                staffCombo.addItem(u);
            }
        } catch (SQLException ignored) {
            // handled on action
        }
    }

    public void reloadList(String selectId) {
        loadStaffList();
        try {
            List<Complaint> all = repository.findAll();
            suppressingPickerEvent = true;
            complaintPicker.removeAllItems();
            String matchItem = null;
            for (Complaint c : all) {
                String label = c.getId() + " — " + (c.getTitle().length() > 28 ? c.getTitle().substring(0, 28) + "..." : c.getTitle());
                complaintPicker.addItem(label);
                if (selectId != null && c.getId().equals(selectId)) {
                    matchItem = label;
                }
            }
            if (matchItem != null) {
                complaintPicker.setSelectedItem(matchItem);
            }
            suppressingPickerEvent = false;

            if (selectId != null) {
                loadComplaintById(selectId);
            } else if (currentComplaint != null && all.stream().anyMatch(c -> c.getId().equals(currentComplaint.getId()))) {
                loadComplaintById(currentComplaint.getId());
            } else if (!all.isEmpty()) {
                loadComplaintById(all.get(0).getId());
            } else {
                currentComplaint = null;
                metaBadge.setText("No complaints in database");
                submitterBadge.setText("Submitted by: -");
                historyModel.setRowCount(0);
                assignmentModel.setRowCount(0);
            }
        } catch (SQLException ex) {
            suppressingPickerEvent = false;
            JOptionPane.showMessageDialog(this, "Could not load complaint list: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void loadComplaintById(String id) {
        try {
            Optional<Complaint> opt = repository.findById(id);
            if (opt.isEmpty()) {
                metaBadge.setText("Complaint not found: " + id);
                return;
            }
            Complaint c = opt.get();
            currentComplaint = c;

            String demoTag = c.isDemo() ? " | SYNTHETIC DEMO" : " | USER ENTRY";
            String resolvedText = (c.getResolvedAt() == null || c.getResolvedAt().isBlank()) ? "" : " | Resolved: " + c.getResolvedAt().replace('T', ' ');
            metaBadge.setText(c.getId() + " | Submitted: " + c.getSubmittedAt().replace('T', ' ') + resolvedText + demoTag);

            String subDisplay = (c.getSubmittedByName() == null || c.getSubmittedByName().isBlank())
                    ? (c.getSubmittedByUserId() == null ? "Unknown" : c.getSubmittedByUserId())
                    : c.getSubmittedByName() + " (" + c.getSubmittedByUserId() + ")";
            submitterBadge.setText("Submitted by: " + subDisplay);

            titleField.setText(c.getTitle());
            buildingField.setText(c.getBuilding());
            locationField.setText(c.getLocation());
            descriptionArea.setText(c.getDescription());
            categoryCombo.setSelectedItem(c.getCategory());
            suggestedPriorityLabel.setText(c.getSuggestedPriority());
            suggestedPriorityLabel.setForeground(Theme.priorityForeground(c.getSuggestedPriority()));
            finalPriorityCombo.setSelectedItem(c.getFinalPriority());
            statusCombo.setSelectedItem(c.getStatus());
            reviewedCheck.setSelected(c.isPriorityReviewed());
            reasonArea.setText(c.getPriorityReason());
            remarksField.setText(c.getResolutionRemarks());
            duplicateIdsField.setText(c.hasPotentialDuplicates()
                    ? c.getDuplicateOfIds() + String.format(" (max score: %.2f)", c.getMaxSimilarity())
                    : "None flagged");
            historyNoteField.setText("");

            if (c.getAssignedToUserId() == null || c.getAssignedToUserId().isBlank()) {
                currentAssigneeLabel.setText("Currently assigned: Unassigned");
                currentAssigneeLabel.setForeground(Theme.ORANGE_TEXT);
            } else {
                String aName = (c.getAssignedToName() == null || c.getAssignedToName().isBlank()) ? c.getAssignedToUserId() : c.getAssignedToName() + " (" + c.getAssignedToUserId() + ")";
                currentAssigneeLabel.setText("Currently assigned: " + aName);
                currentAssigneeLabel.setForeground(Theme.GREEN_TEXT);
            }

            suppressingPickerEvent = true;
            for (int i = 0; i < complaintPicker.getItemCount(); i++) {
                if (complaintPicker.getItemAt(i).startsWith(c.getId() + " ")) {
                    complaintPicker.setSelectedIndex(i);
                    break;
                }
            }
            suppressingPickerEvent = false;

            refreshAssignments(c.getId());
            refreshHistory(c.getId());
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error loading complaint: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshAssignments(String complaintId) throws SQLException {
        List<MaintenanceAssignment> items = repository.findAssignments(complaintId);
        assignmentModel.setRowCount(0);
        for (MaintenanceAssignment a : items) {
            String staff = (a.getAssignedToName() == null || a.getAssignedToName().isBlank())
                    ? a.getAssignedToUserId() : a.getAssignedToName() + " (" + a.getAssignedToUserId() + ")";
            String time = a.getAssignedAt() == null ? "" : a.getAssignedAt().replace('T', ' ');
            assignmentModel.addRow(new Object[]{staff, a.getAssignedByUserId(), time, a.isActive() ? "Active" : "Previous"});
        }
    }

    private void refreshHistory(String complaintId) throws SQLException {
        List<ResolutionEvent> events = repository.findHistory(complaintId);
        historyModel.setRowCount(0);
        for (ResolutionEvent ev : events) {
            String time = ev.getEventTime() == null ? "" : ev.getEventTime().replace('T', ' ');
            String transition = (ev.getOldStatus() == null || ev.getOldStatus().isBlank())
                    ? "Created → " + ev.getNewStatus()
                    : ev.getOldStatus() + " → " + ev.getNewStatus();
            historyModel.addRow(new Object[]{time, transition, ev.getNote(), ev.getActorUserId() == null ? "-" : ev.getActorUserId()});
        }
    }

    private void assignStaff() {
        if (currentComplaint == null) return;
        User selectedStaff = (User) staffCombo.getSelectedItem();
        if (selectedStaff == null) {
            JOptionPane.showMessageDialog(this, "No maintenance staff member selected.", "Assignment Error", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            complaintService.assignComplaint(
                    currentUser,
                    currentComplaint.getId(),
                    selectedStaff.getUserId(),
                    assignNoteField.getText().trim()
            );
            assignNoteField.setText("");
            JOptionPane.showMessageDialog(this,
                    "Assigned " + currentComplaint.getId() + " to " + selectedStaff.displayLabel() + ".",
                    "Staff Assigned", JOptionPane.INFORMATION_MESSAGE);
            loadComplaintById(currentComplaint.getId());
            onDataChanged.run();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Assignment failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void saveChanges() {
        if (currentComplaint == null) return;
        String oldStatus = currentComplaint.getStatus();
        currentComplaint.setTitle(titleField.getText().trim());
        currentComplaint.setBuilding(buildingField.getText().trim());
        currentComplaint.setLocation(locationField.getText().trim());
        currentComplaint.setDescription(descriptionArea.getText().trim());
        currentComplaint.setCategory(String.valueOf(categoryCombo.getSelectedItem()));
        currentComplaint.setFinalPriority(String.valueOf(finalPriorityCombo.getSelectedItem()));
        currentComplaint.setStatus(String.valueOf(statusCombo.getSelectedItem()));
        currentComplaint.setPriorityReviewed(reviewedCheck.isSelected());
        currentComplaint.setResolutionRemarks(remarksField.getText().trim());

        String note = historyNoteField.getText().trim();
        if (note.isEmpty()) {
            note = oldStatus.equals(currentComplaint.getStatus())
                    ? "Admin reviewed/updated details (Priority: " + currentComplaint.getFinalPriority() + ")."
                    : "Admin changed status from " + oldStatus + " to " + currentComplaint.getStatus() + ".";
        }

        try {
            complaintService.updateComplaintAsAdmin(currentUser, currentComplaint, oldStatus, note);
            JOptionPane.showMessageDialog(this, "Changes saved for " + currentComplaint.getId() + ".", "Updated", JOptionPane.INFORMATION_MESSAGE);
            loadComplaintById(currentComplaint.getId());
            onDataChanged.run();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to update complaint: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void reanalyzeCurrent() {
        if (currentComplaint == null) return;
        reanalyzeBtn.setEnabled(false);
        saveBtn.setEnabled(false);

        String title = titleField.getText().trim();
        String desc = descriptionArea.getText().trim();
        String bldg = buildingField.getText().trim();
        String loc = locationField.getText().trim();
        String excludeId = currentComplaint.getId();

        SwingWorker<AnalysisResult, Void> worker = new SwingWorker<>() {
            @Override
            protected AnalysisResult doInBackground() throws Exception {
                return complaintService.analyzeDraft(title, desc, bldg, loc, excludeId);
            }

            @Override
            protected void done() {
                reanalyzeBtn.setEnabled(true);
                saveBtn.setEnabled(true);
                try {
                    AnalysisResult res = get();
                    currentComplaint.setSuggestedPriority(res.getSuggestedPriority());
                    currentComplaint.setPriorityReason(res.getPriorityReason());
                    suggestedPriorityLabel.setText(res.getSuggestedPriority());
                    suggestedPriorityLabel.setForeground(Theme.priorityForeground(res.getSuggestedPriority()));
                    reasonArea.setText(res.getPriorityReason());
                    categoryCombo.setSelectedItem(res.getPredictedCategory());

                    if (res.getPotentialDuplicates().isEmpty()) {
                        currentComplaint.setDuplicateOfIds("");
                        currentComplaint.setMaxSimilarity(0.0);
                        duplicateIdsField.setText("None flagged above threshold " + String.format("%.2f", res.getSimilarityThreshold()));
                    } else {
                        String ids = res.getPotentialDuplicates().stream()
                                .map(DuplicateMatch::getComplaintId)
                                .collect(Collectors.joining(", "));
                        double maxScore = res.getPotentialDuplicates().stream()
                                .mapToDouble(DuplicateMatch::getCombinedScore)
                                .max().orElse(0.0);
                        currentComplaint.setDuplicateOfIds(ids);
                        currentComplaint.setMaxSimilarity(maxScore);
                        duplicateIdsField.setText(ids + String.format(" (max score: %.2f)", maxScore));
                    }
                    historyNoteField.setText("Re-analyzed via Python (" + res.getEngine() + "). Review before saving.");
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(ComplaintDetailsPanel.this,
                            "Re-analysis failed: " + cause.getMessage(),
                            "Analysis Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private JPanel wrap(String label, java.awt.Component comp) {
        JPanel p = new JPanel(new BorderLayout(0, 3));
        p.setOpaque(false);
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_SMALL.deriveFont(java.awt.Font.BOLD));
        l.setForeground(Theme.TEXT_SECONDARY);
        p.add(l, BorderLayout.NORTH);
        p.add(comp, BorderLayout.CENTER);
        return p;
    }
}
