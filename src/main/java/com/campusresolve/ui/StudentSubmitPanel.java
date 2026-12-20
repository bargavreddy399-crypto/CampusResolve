package com.campusresolve.ui;

import com.campusresolve.model.AnalysisResult;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.ComplaintStatus;
import com.campusresolve.model.DuplicateMatch;
import com.campusresolve.model.User;
import com.campusresolve.service.ComplaintService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.function.Consumer;

/**
 * Student / Faculty complaint submission screen.
 * Automatically binds submitted complaints to the authenticated user and supports
 * optional building, floor, and room selection + non-blocking Python analysis preview.
 */
public class StudentSubmitPanel extends JPanel {

    private final User currentUser;
    private final ComplaintService complaintService;
    private final Consumer<String> onSubmitted;

    private final JTextField titleField = new JTextField();
    private final JComboBox<String> buildingCombo = new JComboBox<>(Complaint.SAMPLE_BUILDINGS.toArray(new String[0]));
    private final JComboBox<String> floorCombo = new JComboBox<>(Complaint.SAMPLE_FLOORS.toArray(new String[0]));
    private final JTextField roomField = new JTextField();
    private final JTextArea descriptionArea = new JTextArea(6, 32);
    private final JProgressBar progressBar = new JProgressBar();
    private final JButton analyzeBtn = new JButton("Preview Python Analysis");
    private final JButton submitBtn = new JButton("Submit Complaint");

    private final JLabel previewCategory = new JLabel("Run preview to analyze");
    private final JLabel previewPriority = new JLabel("Pending Admin Review");
    private final JTextArea previewDetails = new JTextArea(7, 26);

    private AnalysisResult lastAnalysis = null;

    public StudentSubmitPanel(User currentUser, ComplaintService complaintService, Consumer<String> onSubmitted) {
        this.currentUser = currentUser;
        this.complaintService = complaintService;
        this.onSubmitted = onSubmitted;

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("Submit a Campus Complaint");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("Submitting as " + currentUser.displayLabel()
                + " — complaints are automatically linked to your account for status tracking.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        header.add(h1);
        header.add(Box.createVerticalStrut(2));
        header.add(sub);
        add(header, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(1, 2, 18, 0));
        grid.setOpaque(false);

        // Left: Submission form
        JPanel formCard = new JPanel(new BorderLayout(0, 12));
        formCard.setBackground(Theme.CARD_BG);
        formCard.setBorder(Theme.cardBorder());
        JLabel formHeading = new JLabel("Issue Details");
        formHeading.setFont(Theme.FONT_SECTION);
        formCard.add(formHeading, BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 0, 6, 0);
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1.0;
        gc.gridx = 0;
        int r = 0;

        buildingCombo.setEditable(true);
        floorCombo.setEditable(true);
        roomField.putClientProperty("JTextField.placeholderText", "e.g., Room 204, Lab 2, Men's Restroom");
        titleField.putClientProperty("JTextField.placeholderText", "Brief summary of the maintenance problem");
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        descriptionArea.setFont(Theme.FONT_BODY);

        gc.gridy = r++; fields.add(wrap("Complaint Title *", titleField), gc);
        gc.gridy = r++; fields.add(wrap("Campus Building *", buildingCombo), gc);

        JPanel locRow = new JPanel(new GridLayout(1, 2, 12, 0));
        locRow.setOpaque(false);
        locRow.add(wrap("Floor *", floorCombo));
        locRow.add(wrap("Room Number / Area *", roomField));
        gc.gridy = r++; fields.add(locRow, gc);

        gc.gridy = r++;
        gc.weighty = 1.0;
        gc.fill = GridBagConstraints.BOTH;
        fields.add(wrap("Detailed Description *", new JScrollPane(descriptionArea)), gc);

        formCard.add(fields, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.setOpaque(false);
        progressBar.setIndeterminate(true);
        progressBar.setStringPainted(true);
        progressBar.setString("Analyzing complaint with Python...");
        progressBar.setVisible(false);
        bottom.add(progressBar, BorderLayout.NORTH);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnRow.setOpaque(false);
        JButton clearBtn = new JButton("Clear");
        clearBtn.addActionListener(e -> resetForm());
        analyzeBtn.setBackground(Theme.NAVY_ACTIVE);
        analyzeBtn.setForeground(Color.WHITE);
        analyzeBtn.addActionListener(e -> runPreviewAnalysis());
        submitBtn.setBackground(Theme.GREEN_SOLID);
        submitBtn.setForeground(Color.WHITE);
        submitBtn.setFont(Theme.FONT_BODY_BOLD);
        submitBtn.addActionListener(e -> submit());
        btnRow.add(clearBtn);
        btnRow.add(analyzeBtn);
        btnRow.add(submitBtn);
        bottom.add(btnRow, BorderLayout.SOUTH);
        formCard.add(bottom, BorderLayout.SOUTH);

        // Right: Transparent AI preview
        JPanel previewCard = new JPanel(new BorderLayout(0, 12));
        previewCard.setBackground(Theme.CARD_BG);
        previewCard.setBorder(Theme.cardBorder());
        JLabel prevHeading = new JLabel("Intelligent Pre-Check (Optional Preview)");
        prevHeading.setFont(Theme.FONT_SECTION);
        previewCard.add(prevHeading, BorderLayout.NORTH);

        JPanel prevBody = new JPanel();
        prevBody.setOpaque(false);
        prevBody.setLayout(new BoxLayout(prevBody, BoxLayout.Y_AXIS));

        JPanel boxes = new JPanel(new GridLayout(1, 2, 12, 0));
        boxes.setOpaque(false);
        boxes.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
        boxes.setAlignmentX(Component.LEFT_ALIGNMENT);
        boxes.add(metricBox("Predicted Category", previewCategory));
        boxes.add(metricBox("Suggested Priority", previewPriority));
        prevBody.add(boxes);
        prevBody.add(Box.createVerticalStrut(12));

        previewDetails.setEditable(false);
        previewDetails.setLineWrap(true);
        previewDetails.setWrapStyleWord(true);
        previewDetails.setBackground(new Color(0xF8, 0xFA, 0xFC));
        previewDetails.setFont(Theme.FONT_BODY);
        previewDetails.setText("What happens after you submit?\n\n"
                + "1. Your complaint is saved with status Pending.\n"
                + "2. Python checks category, suggested priority reason, and similar complaints.\n"
                + "3. An Administrator reviews the priority (mandatory human review) and assigns Maintenance Staff.\n"
                + "4. Track live status updates and resolution remarks in \"My Complaints\".");
        JScrollPane prevScroll = new JScrollPane(previewDetails);
        prevScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        prevBody.add(prevScroll);

        JLabel disclaimer = new JLabel("Final priority decisions are always reviewed by a Campus Administrator.");
        disclaimer.setFont(Theme.FONT_SMALL);
        disclaimer.setForeground(Theme.TEXT_MUTED);
        previewCard.add(prevBody, BorderLayout.CENTER);
        previewCard.add(disclaimer, BorderLayout.SOUTH);

        grid.add(formCard);
        grid.add(previewCard);
        add(grid, BorderLayout.CENTER);
    }

    private String composeLocation() {
        String floor = floorCombo.getEditor().getItem() == null ? "" : floorCombo.getEditor().getItem().toString().trim();
        String room = roomField.getText().trim();
        if (floor.isEmpty()) return room;
        if (room.isEmpty()) return floor;
        return floor + " — " + room;
    }

    private void runPreviewAnalysis() {
        String title = titleField.getText().trim();
        String desc = descriptionArea.getText().trim();
        String bldg = buildingCombo.getEditor().getItem() == null ? "" : buildingCombo.getEditor().getItem().toString().trim();
        String loc = composeLocation();
        if (title.isEmpty() && desc.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter a title or description first.", "Missing Text", JOptionPane.WARNING_MESSAGE);
            return;
        }
        setBusy(true);
        SwingWorker<AnalysisResult, Void> worker = new SwingWorker<>() {
            @Override
            protected AnalysisResult doInBackground() throws Exception {
                return complaintService.analyzeDraft(title, desc, bldg, loc, null);
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    lastAnalysis = get();
                    previewCategory.setText(lastAnalysis.getPredictedCategory());
                    previewPriority.setText(lastAnalysis.getSuggestedPriority());
                    previewPriority.setForeground(Theme.priorityForeground(lastAnalysis.getSuggestedPriority()));
                    StringBuilder sb = new StringBuilder();
                    sb.append("Priority Reason: ").append(lastAnalysis.getPriorityReason()).append("\n\n");
                    if (!lastAnalysis.getMatchedCategoryKeywords().isEmpty()) {
                        sb.append("Matched keywords: ").append(String.join(", ", lastAnalysis.getMatchedCategoryKeywords())).append("\n\n");
                    }
                    if (lastAnalysis.getPotentialDuplicates().isEmpty()) {
                        sb.append("Duplicate check: No similar complaints found above threshold.");
                    } else {
                        sb.append("Potential similar complaints found (you may still submit — never auto-deleted):\n");
                        for (DuplicateMatch m : lastAnalysis.getPotentialDuplicates()) {
                            sb.append(String.format(" • %s (%s) — score %.2f\n", m.getComplaintId(), m.getTitle(), m.getCombinedScore()));
                        }
                    }
                    previewDetails.setText(sb.toString());
                } catch (Exception ex) {
                    Throwable root = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(StudentSubmitPanel.this,
                            "Analysis unavailable right now: " + root.getMessage() + "\nYou can still submit directly.",
                            "Analysis Notice", JOptionPane.WARNING_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private void submit() {
        String title = titleField.getText().trim();
        String desc = descriptionArea.getText().trim();
        String bldg = buildingCombo.getEditor().getItem() == null ? "" : buildingCombo.getEditor().getItem().toString().trim();
        String floor = floorCombo.getEditor().getItem() == null ? "" : floorCombo.getEditor().getItem().toString().trim();
        String room = roomField.getText().trim();
        String loc = composeLocation();

        try {
            complaintService.validateComplaintInput(title, desc, bldg, loc);
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        // Automatically run Python analysis if user hasn't previewed yet, without blocking Swing EDT.
        if (lastAnalysis == null) {
            setBusy(true);
            SwingWorker<AnalysisResult, Void> worker = new SwingWorker<>() {
                @Override
                protected AnalysisResult doInBackground() {
                    try {
                        return complaintService.analyzeDraft(title, desc, bldg, loc, null);
                    } catch (Exception ignored) {
                        return null; // Gracefully allow submission if Python is unavailable
                    }
                }

                @Override
                protected void done() {
                    setBusy(false);
                    AnalysisResult analysis = null;
                    try { analysis = get(); } catch (Exception ignored) {}
                    persistSubmission(title, desc, bldg, floor, room, loc, analysis);
                }
            };
            worker.execute();
        } else {
            persistSubmission(title, desc, bldg, floor, room, loc, lastAnalysis);
        }
    }

    private void persistSubmission(String title, String desc, String bldg, String floor,
                                   String room, String loc, AnalysisResult analysis) {
        Complaint c = new Complaint();
        c.setTitle(title);
        c.setDescription(desc);
        c.setBuilding(bldg);
        c.setFloor(floor);
        c.setRoomNumber(room);
        c.setLocation(loc);
        c.setCategory(analysis != null ? analysis.getPredictedCategory() : "Other");
        c.setSuggestedPriority(analysis != null ? analysis.getSuggestedPriority() : "Low");
        c.setFinalPriority(c.getSuggestedPriority());
        c.setPriorityReason(analysis != null
                ? analysis.getPriorityReason()
                : "Submitted while automated analyzer was unavailable. Admin review required.");
        c.setPriorityReviewed(false);
        c.setStatus(ComplaintStatus.PENDING.getLabel());
        c.setDemo(false);

        try {
            Complaint saved = complaintService.submitComplaint(currentUser, c, analysis);
            String msg = "Complaint " + saved.getId() + " submitted!\n"
                    + "Category: " + saved.getCategory() + "\n"
                    + "Suggested Priority: " + saved.getSuggestedPriority() + " (awaiting Administrator review)";
            if (saved.hasPotentialDuplicates()) {
                msg += "\nSimilar issue(s) noted: " + saved.getDuplicateOfIds() + " (kept for review).";
            }
            JOptionPane.showMessageDialog(this, msg, "Complaint Submitted", JOptionPane.INFORMATION_MESSAGE);
            resetForm();
            onSubmitted.accept(saved.getId());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not submit complaint: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void resetForm() {
        titleField.setText("");
        roomField.setText("");
        descriptionArea.setText("");
        previewCategory.setText("Run preview to analyze");
        previewPriority.setText("Pending Admin Review");
        previewPriority.setForeground(Theme.TEXT_PRIMARY);
        previewDetails.setText("What happens after you submit?\n\n"
                + "1. Your complaint is saved with status Pending.\n"
                + "2. Python checks category, suggested priority reason, and similar complaints.\n"
                + "3. An Administrator reviews the priority (mandatory human review) and assigns Maintenance Staff.\n"
                + "4. Track live status updates and resolution remarks in \"My Complaints\".");
        lastAnalysis = null;
    }

    private void setBusy(boolean busy) {
        progressBar.setVisible(busy);
        analyzeBtn.setEnabled(!busy);
        submitBtn.setEnabled(!busy);
    }

    private JPanel wrap(String label, Component comp) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_BODY_BOLD);
        l.setForeground(Theme.TEXT_SECONDARY);
        p.add(l, BorderLayout.NORTH);
        p.add(comp, BorderLayout.CENTER);
        return p;
    }

    private JPanel metricBox(String label, JLabel value) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setBackground(new Color(0xF8, 0xFA, 0xFC));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_SMALL);
        l.setForeground(Theme.TEXT_MUTED);
        value.setFont(Theme.FONT_BODY_BOLD);
        value.setForeground(Theme.TEXT_PRIMARY);
        p.add(l, BorderLayout.NORTH);
        p.add(value, BorderLayout.CENTER);
        return p;
    }
}
