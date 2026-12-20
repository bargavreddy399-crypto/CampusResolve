package com.campusresolve.ui;

import com.campusresolve.config.AppSettings;
import com.campusresolve.db.DatabaseManager;
import com.campusresolve.model.PythonHealthStatus;
import com.campusresolve.repository.ComplaintRepository;
import com.campusresolve.service.PythonAnalyzerService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.SQLException;

/**
 * Configuration panel for Python executable path, similarity threshold,
 * subprocess timeout, database information, and demo data reset.
 */
public class SettingsPanel extends JPanel {

    private final ComplaintRepository repository;
    private final DatabaseManager dbManager;
    private final PythonAnalyzerService analyzerService;
    private final Runnable onDataChanged;

    private final JTextField pythonField = new JTextField(28);
    private final JSpinner thresholdSpinner = new JSpinner(new SpinnerNumberModel(0.45, 0.05, 0.99, 0.05));
    private final JSpinner timeoutSpinner = new JSpinner(new SpinnerNumberModel(20, 5, 120, 5));
    private final JLabel pythonStatusLabel = new JLabel("Click 'Test Python Connection' to verify Python and scikit-learn.");
    private final JLabel dbInfoLabel = new JLabel("-");
    private final JLabel scriptInfoLabel = new JLabel("-");

    public SettingsPanel(
            ComplaintRepository repository,
            DatabaseManager dbManager,
            PythonAnalyzerService analyzerService,
            Runnable onDataChanged
    ) {
        this.repository = repository;
        this.dbManager = dbManager;
        this.analyzerService = analyzerService;
        this.onDataChanged = onDataChanged;

        setLayout(new BorderLayout(0, 14));
        setBackground(Theme.CANVAS_BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        // Header
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel h1 = new JLabel("Settings & System Diagnostics");
        h1.setFont(Theme.FONT_TITLE);
        h1.setForeground(Theme.TEXT_PRIMARY);
        JLabel sub = new JLabel("Configure Python integration, TF-IDF duplicate threshold, timeouts, and inspect database status.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        header.add(h1);
        header.add(Box.createVerticalStrut(2));
        header.add(sub);
        add(header, BorderLayout.NORTH);

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));

        // Card 1: Python integration
        JPanel pyCard = new JPanel(new BorderLayout(0, 12));
        pyCard.setBackground(Theme.CARD_BG);
        pyCard.setBorder(Theme.cardBorder());
        JLabel pyTitle = new JLabel("Python Analysis Engine Configuration");
        pyTitle.setFont(Theme.FONT_SECTION);
        pyTitle.setForeground(Theme.TEXT_PRIMARY);
        pyCard.add(pyTitle, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 0, 6, 10);
        gc.anchor = GridBagConstraints.WEST;

        gc.gridx = 0; gc.gridy = 0;
        grid.add(boldLabel("Python Executable:"), gc);
        gc.gridx = 1; gc.fill = GridBagConstraints.HORIZONTAL; gc.weightx = 1;
        JPanel pyRow = new JPanel(new BorderLayout(8, 0));
        pyRow.setOpaque(false);
        pyRow.add(pythonField, BorderLayout.CENTER);
        JButton browseBtn = new JButton("Browse...");
        browseBtn.addActionListener(e -> browsePython());
        pyRow.add(browseBtn, BorderLayout.EAST);
        grid.add(pyRow, gc);

        gc.gridx = 0; gc.gridy = 1; gc.weightx = 0; gc.fill = GridBagConstraints.NONE;
        grid.add(boldLabel("Duplicate Similarity Threshold:"), gc);
        gc.gridx = 1;
        JPanel thRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        thRow.setOpaque(false);
        thRow.add(thresholdSpinner);
        thRow.add(mutedLabel("(0.05 = broad matches, 0.45 = balanced default, 0.80 = strict)"));
        grid.add(thRow, gc);

        gc.gridx = 0; gc.gridy = 2;
        grid.add(boldLabel("Analysis Timeout (seconds):"), gc);
        gc.gridx = 1;
        JPanel toRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toRow.setOpaque(false);
        toRow.add(timeoutSpinner);
        toRow.add(mutedLabel("Prevents hung subprocesses from affecting the desktop app."));
        grid.add(toRow, gc);

        gc.gridx = 0; gc.gridy = 3;
        grid.add(boldLabel("Analyzer Script:"), gc);
        gc.gridx = 1;
        scriptInfoLabel.setFont(Theme.FONT_SMALL);
        scriptInfoLabel.setForeground(Theme.TEXT_SECONDARY);
        grid.add(scriptInfoLabel, gc);

        pyCard.add(grid, BorderLayout.CENTER);

        JPanel pyFooter = new JPanel(new BorderLayout(8, 8));
        pyFooter.setOpaque(false);
        pythonStatusLabel.setFont(Theme.FONT_SMALL.deriveFont(java.awt.Font.BOLD));
        pythonStatusLabel.setForeground(Theme.TEXT_SECONDARY);
        pyFooter.add(pythonStatusLabel, BorderLayout.NORTH);

        JPanel pyBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        pyBtns.setOpaque(false);
        JButton testBtn = new JButton("Test Python Connection");
        testBtn.addActionListener(e -> testPythonConnection(testBtn));
        JButton saveBtn = new JButton("Save Settings");
        saveBtn.setBackground(Theme.BLUE_PRIMARY);
        saveBtn.setForeground(Color.WHITE);
        saveBtn.setFont(Theme.FONT_BODY_BOLD);
        saveBtn.addActionListener(e -> saveSettings());
        pyBtns.add(testBtn);
        pyBtns.add(saveBtn);
        pyFooter.add(pyBtns, BorderLayout.SOUTH);
        pyCard.add(pyFooter, BorderLayout.SOUTH);
        pyCard.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        pyCard.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 290));

        stack.add(pyCard);
        stack.add(Box.createVerticalStrut(16));

        // Card 2: Database & Demo Data
        JPanel dbCard = new JPanel(new BorderLayout(0, 12));
        dbCard.setBackground(Theme.CARD_BG);
        dbCard.setBorder(Theme.cardBorder());
        JLabel dbTitle = new JLabel("Database & Synthetic Demo Data");
        dbTitle.setFont(Theme.FONT_SECTION);
        dbTitle.setForeground(Theme.TEXT_PRIMARY);
        dbCard.add(dbTitle, BorderLayout.NORTH);

        JPanel dbBody = new JPanel();
        dbBody.setOpaque(false);
        dbBody.setLayout(new BoxLayout(dbBody, BoxLayout.Y_AXIS));
        dbInfoLabel.setFont(Theme.FONT_BODY);
        dbInfoLabel.setForeground(Theme.TEXT_PRIMARY);
        JLabel mysqlNote = mutedLabel("To switch to MySQL, set CAMPUSRESOLVE_DB_TYPE=mysql, CAMPUSRESOLVE_MYSQL_URL, CAMPUSRESOLVE_MYSQL_USER, and CAMPUSRESOLVE_MYSQL_PASSWORD before launching.");
        dbBody.add(dbInfoLabel);
        dbBody.add(Box.createVerticalStrut(6));
        dbBody.add(mysqlNote);
        dbCard.add(dbBody, BorderLayout.CENTER);

        JPanel dbBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        dbBtns.setOpaque(false);
        JButton resetDemoBtn = new JButton("Reset & Reload Synthetic Demo Data");
        resetDemoBtn.setForeground(Theme.RED_TEXT);
        resetDemoBtn.addActionListener(e -> resetDemoData());
        dbBtns.add(resetDemoBtn);
        dbCard.add(dbBtns, BorderLayout.SOUTH);
        dbCard.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        dbCard.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 170));

        stack.add(dbCard);
        stack.add(Box.createVerticalGlue());

        add(stack, BorderLayout.CENTER);
        loadSettings();
    }

    public void loadSettings() {
        dbInfoLabel.setText("Active Database: " + dbManager.getConfig().getDisplayTarget());
        scriptInfoLabel.setText(analyzerService.getCliScriptPath().toString());
        try {
            AppSettings s = repository.loadSettings();
            pythonField.setText(s.getPythonExecutable());
            thresholdSpinner.setValue(s.getSimilarityThreshold());
            timeoutSpinner.setValue(s.getAnalysisTimeoutSeconds());
        } catch (SQLException ex) {
            pythonStatusLabel.setText("Could not load settings from DB: " + ex.getMessage());
            pythonStatusLabel.setForeground(Theme.RED_TEXT);
        }
    }

    private void saveSettings() {
        AppSettings s = new AppSettings(
                pythonField.getText(),
                ((Number) thresholdSpinner.getValue()).doubleValue(),
                ((Number) timeoutSpinner.getValue()).intValue()
        );
        try {
            repository.saveSettings(s);
            JOptionPane.showMessageDialog(this, "Settings saved successfully.", "Saved", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Failed to save settings: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void testPythonConnection(JButton testBtn) {
        String exe = pythonField.getText().trim();
        int timeout = ((Number) timeoutSpinner.getValue()).intValue();
        testBtn.setEnabled(false);
        pythonStatusLabel.setText("Testing Python connection...");
        pythonStatusLabel.setForeground(Theme.TEXT_MUTED);

        SwingWorker<PythonHealthStatus, Void> worker = new SwingWorker<>() {
            @Override
            protected PythonHealthStatus doInBackground() {
                return analyzerService.checkHealth(exe, timeout);
            }

            @Override
            protected void done() {
                testBtn.setEnabled(true);
                try {
                    PythonHealthStatus status = get();
                    pythonStatusLabel.setText(status.message());
                    if (status.available() && status.sklearnAvailable()) {
                        pythonStatusLabel.setForeground(Theme.GREEN_TEXT);
                    } else if (status.available()) {
                        pythonStatusLabel.setForeground(Theme.ORANGE_TEXT);
                    } else {
                        pythonStatusLabel.setForeground(Theme.RED_TEXT);
                    }
                } catch (Exception ex) {
                    pythonStatusLabel.setText("Health check error: " + ex.getMessage());
                    pythonStatusLabel.setForeground(Theme.RED_TEXT);
                }
            }
        };
        worker.execute();
    }

    private void browsePython() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select Python Executable (python.exe)");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            pythonField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void resetDemoData() {
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "This will delete all current complaints and reload the 15 clearly labeled synthetic demo complaints.\nContinue?",
                "Confirm Reset",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
        );
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            int inserted = dbManager.resetAndSeedDemoData();
            JOptionPane.showMessageDialog(this, "Loaded " + inserted + " synthetic demo complaints.", "Demo Data Reset", JOptionPane.INFORMATION_MESSAGE);
            onDataChanged.run();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Failed to reset demo data: " + ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JLabel boldLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(Theme.FONT_BODY_BOLD);
        l.setForeground(Theme.TEXT_SECONDARY);
        return l;
    }

    private JLabel mutedLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(Theme.FONT_SMALL);
        l.setForeground(Theme.TEXT_MUTED);
        return l;
    }
}
