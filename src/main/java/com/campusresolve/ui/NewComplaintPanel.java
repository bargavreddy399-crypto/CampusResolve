package com.campusresolve.ui;

import com.campusresolve.model.AnalysisResult;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.ComplaintStatus;
import com.campusresolve.model.DuplicateMatch;
import com.campusresolve.service.ComplaintService;
import com.campusresolve.ui.components.BadgeRenderer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.Consumer;

/**
 * Complaint registration screen with non-blocking Python analysis, transparent
 * priority reasons, human-review confirmation, and TF-IDF duplicate matches.
 */
public class NewComplaintPanel extends JPanel {

    private final ComplaintService complaintService;
    private final Consumer<String> onComplaintCreated;

    private final JTextField titleField = new JTextField();
    private final JTextArea descriptionArea = new JTextArea(5, 32);
    private final JComboBox<String> buildingCombo = new JComboBox<>(Complaint.SAMPLE_BUILDINGS.toArray(new String[0]));
    private final JTextField locationField = new JTextField();
    private final JComboBox<String> categoryCombo = new JComboBox<>(Complaint.CATEGORIES.toArray(new String[0]));
    private final JComboBox<String> finalPriorityCombo = new JComboBox<>(new String[]{"High", "Medium", "Low"});
    private final JCheckBox humanReviewCheck = new JCheckBox("I have reviewed and confirmed the final priority decision");

    private final JButton analyzeBtn = new JButton("Analyze with Python");
    private final JButton submitBtn = new JButton("Register Complaint");
    private final JButton clearBtn = new JButton("Clear Form");
    private final JProgressBar progressBar = new JProgressBar();

    private final JLabel suggestedCatLabel = new JLabel("Not analyzed yet");
    private final JLabel suggestedPrioLabel = new JLabel("Not analyzed yet");
    private final JLabel engineLabel = new JLabel("Engine: ready");
    private final JTextArea reasonArea = new JTextArea(4, 28);
    private final JLabel dupSummaryLabel = new JLabel("Run analysis to check for similar complaints.");
    private final DefaultTableModel dupTableModel;

    private AnalysisResult lastAnalysis = null;

    public NewComplaintPanel(ComplaintService complaintService, Consumer<String> onComplaintCreated) {
        this.complaintService = complaintService;
        this.onComplaintCreated = onComplaintCreated;

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("Register New Complaint");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("Describe the campus issue, run intelligent analysis (runs asynchronously), review priority, and check duplicates.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        header.add(h1);
        header.add(Box.createVerticalStrut(2));
        header.add(sub);
        add(header, BorderLayout.NORTH);

        // Two-column main area
        JPanel mainSplit = new JPanel(new java.awt.GridLayout(1, 2, 18, 0));
        mainSplit.setOpaque(false);

        // Left: Input Form
        JPanel formCard = new JPanel(new BorderLayout(0, 12));
        formCard.setBackground(Theme.CARD_BG);
        formCard.setBorder(Theme.cardBorder());

        JLabel formTitle = new JLabel("Complaint Details");
        formTitle.setFont(Theme.FONT_SECTION);
        formTitle.setForeground(Theme.TEXT_PRIMARY);
        formCard.add(formTitle, BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 0, 6, 0);
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1.0;
        gc.gridx = 0;
        int row = 0;

        buildingCombo.setEditable(true);
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        descriptionArea.setFont(Theme.FONT_BODY);

        addField(fields, gc, row++, "Complaint Title *", titleField);
        addField(fields, gc, row++, "Campus Building *", buildingCombo);
        addField(fields, gc, row++, "Specific Location (Room / Floor / Corridor) *", locationField);

        gc.gridy = row++;
        JLabel descLabel = new JLabel("Issue Description *");
        descLabel.setFont(Theme.FONT_BODY_BOLD);
        descLabel.setForeground(Theme.TEXT_SECONDARY);
        fields.add(descLabel, gc);

        gc.gridy = row++;
        gc.weighty = 0.6;
        gc.fill = GridBagConstraints.BOTH;
        JScrollPane descScroll = new JScrollPane(descriptionArea);
        descScroll.setPreferredSize(new Dimension(280, 115));
        fields.add(descScroll, gc);

        gc.weighty = 0;
        gc.fill = GridBagConstraints.HORIZONTAL;

        // Category + Priority row
        JPanel catPrioRow = new JPanel(new java.awt.GridLayout(1, 2, 12, 0));
        catPrioRow.setOpaque(false);
        catPrioRow.add(labeledWrap("Category (auto-filled or manual)", categoryCombo));
        catPrioRow.add(labeledWrap("Final Priority (human decision)", finalPriorityCombo));
        gc.gridy = row++;
        fields.add(catPrioRow, gc);

        finalPriorityCombo.setSelectedItem("Medium");
        humanReviewCheck.setOpaque(false);
        humanReviewCheck.setFont(Theme.FONT_SMALL);
        humanReviewCheck.setForeground(Theme.TEXT_SECONDARY);
        gc.gridy = row++;
        fields.add(humanReviewCheck, gc);

        formCard.add(fields, BorderLayout.CENTER);

        // Action buttons + progress
        JPanel btnPanel = new JPanel(new BorderLayout(0, 8));
        btnPanel.setOpaque(false);
        progressBar.setIndeterminate(true);
        progressBar.setVisible(false);
        progressBar.setStringPainted(true);
        progressBar.setString("Running Python TF-IDF analysis...");
        btnPanel.add(progressBar, BorderLayout.NORTH);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnRow.setOpaque(false);
        clearBtn.addActionListener(e -> resetForm());
        analyzeBtn.setBackground(Theme.NAVY_ACTIVE);
        analyzeBtn.setForeground(Color.WHITE);
        analyzeBtn.setFont(Theme.FONT_BODY_BOLD);
        analyzeBtn.addActionListener(e -> runPythonAnalysis());

        submitBtn.setBackground(Theme.GREEN_SOLID);
        submitBtn.setForeground(Color.WHITE);
        submitBtn.setFont(Theme.FONT_BODY_BOLD);
        submitBtn.addActionListener(e -> submitComplaint());

        btnRow.add(clearBtn);
        btnRow.add(analyzeBtn);
        btnRow.add(submitBtn);
        btnPanel.add(btnRow, BorderLayout.SOUTH);
        formCard.add(btnPanel, BorderLayout.SOUTH);

        // Right: Analysis Results & Duplicates
        JPanel analysisCard = new JPanel(new BorderLayout(0, 12));
        analysisCard.setBackground(Theme.CARD_BG);
        analysisCard.setBorder(Theme.cardBorder());

        JPanel aHeader = new JPanel(new BorderLayout());
        aHeader.setOpaque(false);
        JLabel aTitle = new JLabel("Intelligent Analysis & Duplicate Check");
        aTitle.setFont(Theme.FONT_SECTION);
        aTitle.setForeground(Theme.TEXT_PRIMARY);
        engineLabel.setFont(Theme.FONT_SMALL);
        engineLabel.setForeground(Theme.TEXT_MUTED);
        aHeader.add(aTitle, BorderLayout.WEST);
        aHeader.add(engineLabel, BorderLayout.EAST);
        analysisCard.add(aHeader, BorderLayout.NORTH);

        JPanel aContent = new JPanel();
        aContent.setOpaque(false);
        aContent.setLayout(new BoxLayout(aContent, BoxLayout.Y_AXIS));

        JPanel summaryGrid = new JPanel(new java.awt.GridLayout(1, 2, 12, 0));
        summaryGrid.setOpaque(false);
        summaryGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 68));
        summaryGrid.add(infoBox("Predicted Category", suggestedCatLabel));
        summaryGrid.add(infoBox("Suggested Priority", suggestedPrioLabel));
        summaryGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        aContent.add(summaryGrid);
        aContent.add(Box.createVerticalStrut(12));

        JLabel reasonHeading = new JLabel("Priority Explanation (Transparent Rule Check)");
        reasonHeading.setFont(Theme.FONT_BODY_BOLD);
        reasonHeading.setForeground(Theme.TEXT_SECONDARY);
        reasonHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        aContent.add(reasonHeading);
        aContent.add(Box.createVerticalStrut(4));

        reasonArea.setEditable(false);
        reasonArea.setLineWrap(true);
        reasonArea.setWrapStyleWord(true);
        reasonArea.setBackground(new Color(0xF8, 0xFA, 0xFC));
        reasonArea.setFont(Theme.FONT_SMALL);
        reasonArea.setText("Click \"Analyze with Python\" to get transparent category matching, suggested priority reason, and duplicate scores.\n\nNote: Final priority decisions always require human review.");
        JScrollPane reasonScroll = new JScrollPane(reasonArea);
        reasonScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
        reasonScroll.setPreferredSize(new Dimension(280, 92));
        reasonScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        aContent.add(reasonScroll);
        aContent.add(Box.createVerticalStrut(12));

        JLabel notice = new JLabel("Reminder: Potential duplicates are flagged for review and never auto-deleted.");
        notice.setFont(Theme.FONT_SMALL);
        notice.setForeground(Theme.ORANGE_TEXT);
        notice.setAlignmentX(Component.LEFT_ALIGNMENT);
        aContent.add(notice);
        aContent.add(Box.createVerticalStrut(6));

        dupSummaryLabel.setFont(Theme.FONT_BODY_BOLD);
        dupSummaryLabel.setForeground(Theme.TEXT_PRIMARY);
        dupSummaryLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        aContent.add(dupSummaryLabel);
        aContent.add(Box.createVerticalStrut(6));

        dupTableModel = new DefaultTableModel(new String[]{"ID", "Title", "Location", "Text Sim", "Score", "Status"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        JTable dupTable = new JTable(dupTableModel);
        dupTable.getColumnModel().getColumn(0).setPreferredWidth(75);
        dupTable.getColumnModel().getColumn(1).setPreferredWidth(155);
        dupTable.getColumnModel().getColumn(2).setPreferredWidth(95);
        dupTable.getColumnModel().getColumn(3).setPreferredWidth(62);
        dupTable.getColumnModel().getColumn(4).setPreferredWidth(58);
        dupTable.getColumnModel().getColumn(5).setPreferredWidth(85);
        dupTable.getColumnModel().getColumn(5).setCellRenderer(new BadgeRenderer(BadgeRenderer.Mode.STATUS));
        JScrollPane dupScroll = new JScrollPane(dupTable);
        dupScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        dupScroll.setPreferredSize(new Dimension(320, 180));
        aContent.add(dupScroll);

        analysisCard.add(aContent, BorderLayout.CENTER);

        mainSplit.add(formCard);
        mainSplit.add(analysisCard);
        add(mainSplit, BorderLayout.CENTER);
    }

    private void runPythonAnalysis() {
        String title = titleField.getText().trim();
        String description = descriptionArea.getText().trim();
        String building = buildingCombo.getEditor().getItem() == null ? "" : buildingCombo.getEditor().getItem().toString().trim();
        String location = locationField.getText().trim();

        if (title.isEmpty() && description.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Please enter a complaint title or description before running analysis.",
                    "Missing Input", JOptionPane.WARNING_MESSAGE);
            return;
        }

        analyzeBtn.setEnabled(false);
        submitBtn.setEnabled(false);
        progressBar.setVisible(true);

        // Background worker so Swing EDT never blocks during subprocess Python analysis
        SwingWorker<AnalysisResult, Void> worker = new SwingWorker<>() {
            @Override
            protected AnalysisResult doInBackground() throws Exception {
                return complaintService.analyzeDraft(title, description, building, location, null);
            }

            @Override
            protected void done() {
                analyzeBtn.setEnabled(true);
                submitBtn.setEnabled(true);
                progressBar.setVisible(false);
                try {
                    AnalysisResult res = get();
                    lastAnalysis = res;
                    displayAnalysisResult(res);
                } catch (Exception ex) {
                    Throwable root = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(
                            NewComplaintPanel.this,
                            "Python analysis failed:\n" + root.getMessage()
                                    + "\n\nYou can still choose category and priority manually or configure Python in Settings.",
                            "Analysis Error",
                            JOptionPane.ERROR_MESSAGE
                    );
                }
            }
        };
        worker.execute();
    }

    private void displayAnalysisResult(AnalysisResult res) {
        engineLabel.setText("Engine: " + res.getEngine() + " (threshold " + String.format("%.2f", res.getSimilarityThreshold()) + ")");
        suggestedCatLabel.setText(String.format("%s (%.0f%% conf.)", res.getPredictedCategory(), res.getCategoryConfidence() * 100));
        suggestedPrioLabel.setText(res.getSuggestedPriority());
        suggestedPrioLabel.setForeground(Theme.priorityForeground(res.getSuggestedPriority()));

        categoryCombo.setSelectedItem(res.getPredictedCategory());
        finalPriorityCombo.setSelectedItem(res.getSuggestedPriority());
        humanReviewCheck.setSelected(false);

        StringBuilder reasonText = new StringBuilder();
        reasonText.append(res.getPriorityReason());
        if (!res.getMatchedCategoryKeywords().isEmpty()) {
            reasonText.append("\nMatched category keywords: ").append(String.join(", ", res.getMatchedCategoryKeywords()));
        }
        if (!res.getWarnings().isEmpty()) {
            reasonText.append("\nNotes: ").append(String.join(" | ", res.getWarnings()));
        }
        reasonArea.setText(reasonText.toString());

        dupTableModel.setRowCount(0);
        if (res.getPotentialDuplicates().isEmpty()) {
            dupSummaryLabel.setText("No potential duplicates above threshold " + String.format("%.2f", res.getSimilarityThreshold()) + ".");
            dupSummaryLabel.setForeground(Theme.GREEN_TEXT);
        } else {
            dupSummaryLabel.setText(res.getPotentialDuplicates().size() + " potential duplicate(s) found — review before escalating:");
            dupSummaryLabel.setForeground(Theme.RED_TEXT);
            for (DuplicateMatch m : res.getPotentialDuplicates()) {
                dupTableModel.addRow(new Object[]{
                        m.getComplaintId(),
                        m.getTitle(),
                        m.getBuilding() + " / " + m.getLocation(),
                        String.format("%.2f", m.getTextSimilarity()),
                        String.format("%.2f", m.getCombinedScore()),
                        m.getStatus()
                });
            }
        }
    }

    private void submitComplaint() {
        String title = titleField.getText().trim();
        String description = descriptionArea.getText().trim();
        String building = buildingCombo.getEditor().getItem() == null ? "" : buildingCombo.getEditor().getItem().toString().trim();
        String location = locationField.getText().trim();

        try {
            complaintService.validateComplaintInput(title, description, building, location);
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!humanReviewCheck.isSelected()) {
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "You have not checked human review confirmation for the final priority (" + finalPriorityCombo.getSelectedItem() + ").\nSave as Pending Human Review?",
                    "Human Review Reminder",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE
            );
            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
        }

        Complaint c = new Complaint();
        c.setTitle(title);
        c.setDescription(description);
        c.setBuilding(building);
        c.setLocation(location);
        c.setCategory(String.valueOf(categoryCombo.getSelectedItem()));
        c.setSuggestedPriority(lastAnalysis != null ? lastAnalysis.getSuggestedPriority() : String.valueOf(finalPriorityCombo.getSelectedItem()));
        c.setFinalPriority(String.valueOf(finalPriorityCombo.getSelectedItem()));
        c.setPriorityReason(lastAnalysis != null
                ? lastAnalysis.getPriorityReason()
                : "Manual entry without automated analysis. Human review required.");
        c.setPriorityReviewed(humanReviewCheck.isSelected());
        c.setStatus(ComplaintStatus.PENDING.getLabel());
        c.setDemo(false);

        try {
            Complaint saved = complaintService.registerComplaint(c, lastAnalysis);
            String msg = "Complaint " + saved.getId() + " registered successfully.";
            if (saved.hasPotentialDuplicates()) {
                msg += "\nFlagged potential duplicate(s): " + saved.getDuplicateOfIds() + " (kept for human review).";
            }
            JOptionPane.showMessageDialog(this, msg, "Saved", JOptionPane.INFORMATION_MESSAGE);
            resetForm();
            onComplaintCreated.accept(saved.getId());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not save complaint: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void resetForm() {
        titleField.setText("");
        descriptionArea.setText("");
        locationField.setText("");
        categoryCombo.setSelectedIndex(0);
        finalPriorityCombo.setSelectedItem("Medium");
        humanReviewCheck.setSelected(false);
        suggestedCatLabel.setText("Not analyzed yet");
        suggestedPrioLabel.setText("Not analyzed yet");
        suggestedPrioLabel.setForeground(Theme.TEXT_PRIMARY);
        reasonArea.setText("Click \"Analyze with Python\" to get transparent category matching, suggested priority reason, and duplicate scores.\n\nNote: Final priority decisions always require human review.");
        dupSummaryLabel.setText("Run analysis to check for similar complaints.");
        dupSummaryLabel.setForeground(Theme.TEXT_PRIMARY);
        dupTableModel.setRowCount(0);
        engineLabel.setText("Engine: ready");
        lastAnalysis = null;
    }

    private void addField(JPanel panel, GridBagConstraints gc, int row, String label, Component comp) {
        gc.gridy = row;
        JPanel wrap = labeledWrap(label, comp);
        panel.add(wrap, gc);
    }

    private JPanel labeledWrap(String labelText, Component comp) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel label = new JLabel(labelText);
        label.setFont(Theme.FONT_BODY_BOLD);
        label.setForeground(Theme.TEXT_SECONDARY);
        p.add(label, BorderLayout.NORTH);
        p.add(comp, BorderLayout.CENTER);
        return p;
    }

    private JPanel infoBox(String title, JLabel value) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setBackground(new Color(0xF8, 0xFA, 0xFC));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        JLabel lbl = new JLabel(title);
        lbl.setFont(Theme.FONT_SMALL);
        lbl.setForeground(Theme.TEXT_MUTED);
        value.setFont(Theme.FONT_BODY_BOLD);
        value.setForeground(Theme.TEXT_PRIMARY);
        p.add(lbl, BorderLayout.NORTH);
        p.add(value, BorderLayout.CENTER);
        return p;
    }
}
